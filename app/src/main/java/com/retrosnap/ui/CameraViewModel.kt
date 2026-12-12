package com.retrosnap.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.retrosnap.camera.Camera2Controller
import com.retrosnap.camera.CameraInventoryCache
import com.retrosnap.camera.CameraInventoryProvider
import com.retrosnap.model.CameraInventory
import com.retrosnap.model.CaptureMode
import com.retrosnap.model.CaptureRecipe
import com.retrosnap.model.FilmPreset
import com.retrosnap.model.FilterCatalog
import com.retrosnap.model.FilterFamily
import com.retrosnap.model.FilterSettings
import com.retrosnap.model.FrontOptics
import com.retrosnap.model.LargeFormatMath
import com.retrosnap.model.PlateFormat
import com.retrosnap.model.PlateLayout
import com.retrosnap.model.PlateOptics
import com.retrosnap.model.TlrFormat
import com.retrosnap.model.TlrLayout
import com.retrosnap.model.TlrOptics
import java.time.LocalDate
import com.retrosnap.model.FlashMode
import com.retrosnap.model.JpegFrame
import com.retrosnap.model.LensFacing
import com.retrosnap.model.LensOption
import com.retrosnap.model.PolaroidFormat
import com.retrosnap.model.PolaroidOptics
import com.retrosnap.model.PolaroidLayout
import com.retrosnap.model.PreviewDimensions
import com.retrosnap.photo.LocationProvider
import com.retrosnap.photo.PhotoExifData
import com.retrosnap.photo.PhotoProcessor
import com.retrosnap.photo.PhotoSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CameraUiState(
    val cameraPermission: Boolean = false,
    val storagePermission: Boolean = true,
    val isDiscovering: Boolean = true,
    val inventory: CameraInventory = CameraInventory(),
    val facing: LensFacing = LensFacing.BACK,
    val lenses: List<LensOption> = emptyList(),
    val selectedLensKey: String? = null,
    val flashMode: FlashMode = FlashMode.AUTO,
    val flashAvailable: Boolean = false,
    val mode: CaptureMode = CaptureMode.DIGICAM,
    val digicamPresetId: String = FilterCatalog.defaultPresetId(CaptureMode.DIGICAM),
    val instantPresetId: String = FilterCatalog.defaultPresetId(CaptureMode.INSTANT),
    val polaroidPresetId: String = FilterCatalog.defaultPresetId(CaptureMode.OLD_POLAROID),
    val polaroidTargetMm: Int = PolaroidLayout.DEFAULT_FOCAL_MM,
    val polaroidFormat: PolaroidFormat = PolaroidFormat.SQUARE,
    val polaroidFrameEnabled: Boolean = true,
    val largeFormatPresetId: String = FilterCatalog.defaultPresetId(CaptureMode.LARGE_FORMAT),
    val plateTargetMm: Int = PlateLayout.DEFAULT_FOCAL_MM,
    val plateFormat: PlateFormat = PlateFormat.RATIO_3_4,
    val plateGridEnabled: Boolean = true,
    val tlrPresetId: String = FilterCatalog.defaultPresetId(CaptureMode.TLR_FILM),
    val tlrFormat: TlrFormat = TlrFormat.SQUARE,
    val tlrTargetMm: Int = TlrLayout.TARGET_MM,
    val tlrGridEnabled: Boolean = true,
    val tlrLightLeakEnabled: Boolean = false,
    val tlrPaperTextureEnabled: Boolean = false,
    val instantBrandWatermark: Boolean = true,
    val polaroidBrandWatermark: Boolean = true,
    val dateOverrideEpochDay: Long? = null,
    val shotSeed: Int = 0,
    val dateStamp: Boolean = true,
    val cameraReady: Boolean = false,
    val isSwitching: Boolean = false,
    val isCapturing: Boolean = false,
    val lastPhotoUri: Uri? = null,
    val preview: PreviewDimensions? = null,
    val errorMessage: String? = null,
    val filterFamily: FilterFamily = FilterFamily.COLOR,
    val filterPreview: Bitmap? = null,
    val shotCount: Int = 0,
    val savingCount: Int = 0
) {
    val activePresetId: String
        get() = when (mode) {
            CaptureMode.DIGICAM -> digicamPresetId
            CaptureMode.INSTANT -> instantPresetId
            CaptureMode.OLD_POLAROID -> polaroidPresetId
            CaptureMode.LARGE_FORMAT -> largeFormatPresetId
            CaptureMode.TLR_FILM -> tlrPresetId
        }

    val activePreset: FilmPreset
        get() = FilterCatalog.preset(mode, activePresetId)

    /**
     * Optional TLR switches are render modifiers, not catalog presets: they
     * must affect viewfinder, animation and final JPEG equally.
     */
    val renderSettings: FilterSettings
        get() {
            val base = activePreset.settings
            if (mode != CaptureMode.TLR_FILM) return base
            return base.copy(
                lightLeak = if (tlrLightLeakEnabled) {
                    maxOf(base.lightLeak, 0.60f)
                } else {
                    0f
                },
                plateTexture = if (tlrPaperTextureEnabled) {
                    maxOf(base.plateTexture, 0.45f)
                } else {
                    0f
                }
            )
        }

    val presets: List<FilmPreset>
        get() = FilterCatalog.presetsFor(mode, filterFamily)

    val families: List<FilterFamily>
        get() = FilterCatalog.familiesFor(mode)

    val selectedLens: LensOption?
        get() = lenses.firstOrNull { it.key == selectedLensKey } ?: lenses.firstOrNull()

    val isFrontCamera: Boolean
        get() = facing == LensFacing.FRONT

    val plateEffectiveTargetMm: Int
        get() = if (isFrontCamera) FrontOptics.TARGET_MM else plateTargetMm

    val tlrEffectiveTargetMm: Int
        get() = if (isFrontCamera) FrontOptics.TARGET_MM else tlrTargetMm

    val hasFrontCamera: Boolean
        get() = inventory.front.isNotEmpty()

    val hasBackCamera: Boolean
        get() = inventory.back.isNotEmpty()
}

/**
 * MVVM coordinator: pure state in, user intents out. The Camera2 controller owns
 * hardware threading; the ViewModel owns discovery, recipes, processing and
 * persistence.
 */
class CameraViewModel(application: Application) :
    AndroidViewModel(application),
    Camera2Controller.Listener {

    private val app = application
    private val prefs = app.getSharedPreferences(PREFS, 0)
    private val inventoryProvider = CameraInventoryProvider(app)
    private val controller = Camera2Controller(app, this)

    private val savedMode = runCatching {
        CaptureMode.valueOf(prefs.getString(KEY_MODE, CaptureMode.DIGICAM.name)!!)
    }.getOrDefault(CaptureMode.DIGICAM)
    private val savedDigicamPreset = prefs.getString(
        KEY_DIGICAM_PRESET,
        FilterCatalog.defaultPresetId(CaptureMode.DIGICAM)
    ) ?: FilterCatalog.defaultPresetId(CaptureMode.DIGICAM)
    private val savedInstantPreset = prefs.getString(
        KEY_INSTANT_PRESET,
        FilterCatalog.defaultPresetId(CaptureMode.INSTANT)
    ) ?: FilterCatalog.defaultPresetId(CaptureMode.INSTANT)
    private val savedPolaroidPreset = prefs.getString(
        KEY_POLAROID_PRESET,
        FilterCatalog.defaultPresetId(CaptureMode.OLD_POLAROID)
    ) ?: FilterCatalog.defaultPresetId(CaptureMode.OLD_POLAROID)
    private val savedPolaroidTarget = prefs.getInt(
        KEY_POLAROID_TARGET,
        PolaroidLayout.DEFAULT_FOCAL_MM
    ).takeIf { it in PolaroidLayout.FOCAL_STEPS_MM } ?: PolaroidLayout.DEFAULT_FOCAL_MM
    private val savedPolaroidFormat = runCatching {
        PolaroidFormat.valueOf(
            prefs.getString(KEY_POLAROID_FORMAT, PolaroidFormat.SQUARE.name)!!
        )
    }.getOrDefault(PolaroidFormat.SQUARE)
    private val savedPolaroidFrame = prefs.getBoolean(KEY_POLAROID_FRAME, true)
    private val savedLargeFormatPreset = prefs.getString(
        KEY_LARGE_FORMAT_PRESET,
        FilterCatalog.defaultPresetId(CaptureMode.LARGE_FORMAT)
    ) ?: FilterCatalog.defaultPresetId(CaptureMode.LARGE_FORMAT)
    private val savedPlateTarget = prefs.getInt(
        KEY_PLATE_TARGET,
        PlateLayout.DEFAULT_FOCAL_MM
    ).takeIf { PlateOptics.isValidTarget(it) } ?: PlateLayout.DEFAULT_FOCAL_MM
    private val savedPlateFormat = runCatching {
        PlateFormat.valueOf(
            prefs.getString(KEY_PLATE_FORMAT, PlateFormat.RATIO_3_4.name)!!
        )
    }.getOrDefault(PlateFormat.RATIO_3_4)
    private val savedPlateGrid = prefs.getBoolean(KEY_PLATE_GRID, true)
    private val savedTlrPreset = prefs.getString(
        KEY_TLR_PRESET,
        FilterCatalog.defaultPresetId(CaptureMode.TLR_FILM)
    ) ?: FilterCatalog.defaultPresetId(CaptureMode.TLR_FILM)
    private val savedTlrTarget = prefs.getInt(
        KEY_TLR_TARGET,
        TlrLayout.TARGET_MM
    ).takeIf { it in TlrLayout.FOCAL_STEPS_MM } ?: TlrLayout.TARGET_MM
    private val savedTlrFormat = runCatching {
        TlrFormat.valueOf(prefs.getString(KEY_TLR_FORMAT, TlrFormat.SQUARE.name)!!)
    }.getOrDefault(TlrFormat.SQUARE)
    private val savedTlrGrid = prefs.getBoolean(KEY_TLR_GRID, true)
    private val savedTlrLeak = prefs.getBoolean(KEY_TLR_LEAK, false)
    private val savedTlrPaper = prefs.getBoolean(KEY_TLR_PAPER, false)
    private val savedInstantBrand = prefs.getBoolean(KEY_INSTANT_BRAND, true)
    private val savedPolaroidBrand = prefs.getBoolean(KEY_POLAROID_BRAND, true)
    private val savedDateOverride = if (prefs.contains(KEY_DATE_OVERRIDE)) {
        prefs.getLong(KEY_DATE_OVERRIDE, Long.MIN_VALUE)
            .takeIf { it != Long.MIN_VALUE }
    } else {
        null
    }
    private val initialShotSeed = LargeFormatMath.nextSeed(
        (System.nanoTime() xor (System.nanoTime() ushr 32)).toInt()
    )
    private val savedDateStamp = prefs.getBoolean(KEY_DATE_STAMP, true)
    private val savedFlash = runCatching {
        FlashMode.valueOf(prefs.getString(KEY_FLASH, FlashMode.AUTO.name)!!)
    }.getOrDefault(FlashMode.AUTO)
    private val savedLastPhoto = prefs.getString(KEY_LAST_PHOTO, null)
        ?.let { runCatching { Uri.parse(it) }.getOrNull() }

    private val savedActivePresetId = when (savedMode) {
        CaptureMode.DIGICAM -> savedDigicamPreset
        CaptureMode.INSTANT -> savedInstantPreset
        CaptureMode.OLD_POLAROID -> savedPolaroidPreset
        CaptureMode.LARGE_FORMAT -> savedLargeFormatPreset
        CaptureMode.TLR_FILM -> savedTlrPreset
    }

    private val _uiState = MutableStateFlow(
        CameraUiState(
            mode = savedMode,
            digicamPresetId = savedDigicamPreset,
            instantPresetId = savedInstantPreset,
            polaroidPresetId = savedPolaroidPreset,
            polaroidTargetMm = savedPolaroidTarget,
            polaroidFormat = savedPolaroidFormat,
            polaroidFrameEnabled = savedPolaroidFrame,
            largeFormatPresetId = savedLargeFormatPreset,
            plateTargetMm = savedPlateTarget,
            plateFormat = savedPlateFormat,
            plateGridEnabled = savedPlateGrid,
            tlrPresetId = savedTlrPreset,
            tlrFormat = savedTlrFormat,
            tlrTargetMm = savedTlrTarget,
            tlrGridEnabled = savedTlrGrid,
            tlrLightLeakEnabled = savedTlrLeak,
            tlrPaperTextureEnabled = savedTlrPaper,
            instantBrandWatermark = savedInstantBrand,
            polaroidBrandWatermark = savedPolaroidBrand,
            dateOverrideEpochDay = savedDateOverride,
            shotSeed = if (savedMode == CaptureMode.LARGE_FORMAT ||
                savedMode == CaptureMode.TLR_FILM
            ) {
                initialShotSeed
            } else {
                0
            },
            dateStamp = savedDateStamp,
            flashMode = savedFlash,
            lastPhotoUri = savedLastPhoto,
            filterFamily = FilterCatalog.familyFor(savedMode, savedActivePresetId)
        )
    )
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var previewTarget: Camera2Controller.PreviewTarget? = null
    private var isResumed = false
    private var displayRotation = Surface.ROTATION_0
    private var requestedLensKey: String? = null
    private var cameraRequested = false
    private var pendingRecipe: CaptureRecipe? = null
    private var pendingLens: LensOption? = null
    private var lastCaptureAt = 0L
    private var lastSavedCapturedAt = 0L
    private val plateMutex = Mutex()

    init {
        // Show cached lens chips immediately; CameraManager discovery runs
        // in parallel and replaces the cache only when it actually changed.
        val cached = CameraInventoryCache.load(prefs)
        if (cached != null) applyInventory(cached)

        viewModelScope.launch {
            val inventory = withContext(Dispatchers.Default) {
                inventoryProvider.discover()
            }
            if (inventory != cached) applyInventory(inventory)
            CameraInventoryCache.save(prefs, inventory)
        }
    }

    // ---------------------------------------------------------------------
    // Lifecycle and surface plumbing
    // ---------------------------------------------------------------------

    fun onResumed() {
        isResumed = true
        maybeStartCamera()
    }

    fun onPaused() {
        // Keep the camera/session alive through the recents transition.
        // Heavy teardown happens on ON_STOP, which keeps the window
        // animation smooth and makes a quick return nearly instant.
        isResumed = false
    }

    fun onStopped() {
        isResumed = false
        cameraRequested = false
        requestedLensKey = null
        pendingRecipe = null
        pendingLens = null
        controller.stop()
        _uiState.update {
            it.copy(
                cameraReady = false,
                isSwitching = false,
                isCapturing = false,
                filterPreview = null
            )
        }
    }

    fun onCameraPermission(granted: Boolean) {
        _uiState.update { it.copy(cameraPermission = granted) }
        if (granted) maybeStartCamera()
    }

    fun onStoragePermission(granted: Boolean) {
        _uiState.update { it.copy(storagePermission = granted) }
    }

    fun onDisplayRotationChanged(rotation: Int) {
        if (displayRotation == rotation) return
        displayRotation = rotation
        controller.setDisplayRotation(rotation)
    }

    fun onPreviewTargetReady(target: Camera2Controller.PreviewTarget) {
        previewTarget = target
        maybeStartCamera()
    }

    fun onPreviewTargetReleased() {
        previewTarget = null
        cameraRequested = false
        requestedLensKey = null
        pendingRecipe = null
        pendingLens = null
        lastCaptureAt = 0L
        controller.stop()
        _uiState.update {
            it.copy(
                cameraReady = false,
                isSwitching = false,
                isCapturing = false,
                filterPreview = null
            )
        }
    }

    private fun maybeStartCamera(force: Boolean = false) {
        val state = _uiState.value
        val target = previewTarget ?: return
        if (!isResumed || !state.cameraPermission) return
        val lens = state.selectedLens ?: return
        if (!force && cameraRequested && requestedLensKey == lens.key) return
        cameraRequested = true
        requestedLensKey = lens.key
        _uiState.update { it.copy(isSwitching = state.cameraReady, cameraReady = false) }
        controller.start(lens, target, displayRotation)
    }

    private fun restartForLens(lens: LensOption) {
        val target = previewTarget
        if (target == null || !isResumed || !_uiState.value.cameraPermission) {
            // The surface may not be ready yet. Do not mark the camera as
            // requested, otherwise onPreviewTargetReady() would skip opening it.
            cameraRequested = false
            requestedLensKey = null
            return
        }
        cameraRequested = true
        requestedLensKey = lens.key
        pendingRecipe = null
        pendingLens = null
        lastCaptureAt = 0L
        _uiState.update {
            it.copy(
                isSwitching = true,
                cameraReady = false,
                isCapturing = false,
                filterPreview = null
            )
        }
        controller.start(lens, target, displayRotation)
    }

    // ---------------------------------------------------------------------
    // User intents
    // ---------------------------------------------------------------------

    fun selectFacing(facing: LensFacing) {
        val state = _uiState.value
        if (state.facing == facing) return
        val lenses = state.inventory.lensesFor(facing)
        if (lenses.isEmpty()) return
        val plateTarget = if (facing == LensFacing.FRONT) {
            FrontOptics.TARGET_MM
        } else {
            state.plateTargetMm
        }
        val tlrTarget = if (facing == LensFacing.FRONT) {
            FrontOptics.TARGET_MM
        } else {
            TlrLayout.TARGET_MM
        }
        val targetLens = when (state.mode) {
            CaptureMode.OLD_POLAROID ->
                PolaroidOptics.chooseLens(lenses, state.polaroidTargetMm)
            CaptureMode.LARGE_FORMAT ->
                PlateOptics.chooseLens(lenses, plateTarget)
            CaptureMode.TLR_FILM ->
                TlrOptics.chooseLens(lenses, tlrTarget)
            else -> state.inventory.defaultFor(facing)
        } ?: lenses.first()
        val updated = state.copy(
            facing = facing,
            lenses = lenses,
            selectedLensKey = targetLens.key,
            flashAvailable = targetLens.flashAvailable,
            flashMode = if (targetLens.flashAvailable) state.flashMode else FlashMode.OFF
        )
        _uiState.update { updated }
        restartForLens(targetLens)
        controller.setZoomRatio(zoomForMode(updated, targetLens))
    }

    fun selectLens(lens: LensOption) {
        val state = _uiState.value
        if (state.selectedLensKey == lens.key) return
        _uiState.update {
            it.copy(
                selectedLensKey = lens.key,
                flashAvailable = lens.flashAvailable,
                flashMode = if (lens.flashAvailable) it.flashMode else FlashMode.OFF
            )
        }
        restartForLens(lens)
        controller.setZoomRatio(zoomForMode(state, lens))
    }

    fun cycleFlash() {
        val state = _uiState.value
        if (!state.flashAvailable) {
            _uiState.update { it.copy(errorMessage = "На этом объективе нет вспышки.") }
            return
        }
        val next = when (state.flashMode) {
            FlashMode.AUTO -> FlashMode.ON
            FlashMode.ON -> FlashMode.OFF
            FlashMode.OFF -> FlashMode.AUTO
        }
        _uiState.update { it.copy(flashMode = next) }
        controller.setFlashMode(next)
        prefs.edit().putString(KEY_FLASH, next.name).apply()
    }

    fun setMode(mode: CaptureMode) {
        val state = _uiState.value
        if (state.mode == mode) return
        val nextPresetId = presetIdForMode(state, mode)
        val nextFamily = FilterCatalog.familyFor(mode, nextPresetId)
        val currentLens = state.selectedLens
        val targetLens = when (mode) {
            CaptureMode.OLD_POLAROID ->
                PolaroidOptics.chooseLens(state.lenses, state.polaroidTargetMm)
            CaptureMode.LARGE_FORMAT ->
                PlateOptics.chooseLens(state.lenses, state.plateEffectiveTargetMm)
            CaptureMode.TLR_FILM ->
                TlrOptics.chooseLens(state.lenses, state.tlrEffectiveTargetMm)
            else -> currentLens
        }
        val nextSeed = when {
            mode != CaptureMode.LARGE_FORMAT && mode != CaptureMode.TLR_FILM -> 0
            state.shotSeed != 0 -> state.shotSeed
            else -> LargeFormatMath.nextSeed(
                (System.nanoTime() xor (System.nanoTime() ushr 32)).toInt()
            )
        }
        _uiState.update {
            it.copy(
                mode = mode,
                filterFamily = nextFamily,
                selectedLensKey = targetLens?.key ?: it.selectedLensKey,
                flashAvailable = targetLens?.flashAvailable ?: it.flashAvailable,
                flashMode = if (targetLens?.flashAvailable == false) {
                    FlashMode.OFF
                } else {
                    it.flashMode
                },
                shotSeed = nextSeed
            )
        }
        prefs.edit().putString(KEY_MODE, mode.name).apply()

        if (targetLens != null && targetLens.key != currentLens?.key) {
            restartForLens(targetLens)
        }
        controller.setFlashMode(
            if (mode == CaptureMode.LARGE_FORMAT) FlashMode.OFF else state.flashMode
        )
        controller.setZoomRatio(
            if (targetLens != null) zoomForMode(state.copy(mode = mode), targetLens) else 1f
        )
    }

    fun selectFilterFamily(family: FilterFamily) {
        val state = _uiState.value
        if (state.filterFamily == family) return
        val familyPresets = FilterCatalog.presetsFor(state.mode, family)
        if (familyPresets.isEmpty()) return
        val current = state.activePreset
        val nextPreset = if (current.family == family) current else familyPresets.first()
        when (state.mode) {
            CaptureMode.DIGICAM -> {
                _uiState.update {
                    it.copy(filterFamily = family, digicamPresetId = nextPreset.id)
                }
                prefs.edit().putString(KEY_DIGICAM_PRESET, nextPreset.id).apply()
            }

            CaptureMode.INSTANT -> {
                _uiState.update {
                    it.copy(filterFamily = family, instantPresetId = nextPreset.id)
                }
                prefs.edit().putString(KEY_INSTANT_PRESET, nextPreset.id).apply()
            }

            CaptureMode.OLD_POLAROID -> {
                _uiState.update {
                    it.copy(filterFamily = family, polaroidPresetId = nextPreset.id)
                }
                prefs.edit().putString(KEY_POLAROID_PRESET, nextPreset.id).apply()
            }

            CaptureMode.LARGE_FORMAT -> {
                _uiState.update {
                    it.copy(filterFamily = family, largeFormatPresetId = nextPreset.id)
                }
                prefs.edit().putString(KEY_LARGE_FORMAT_PRESET, nextPreset.id).apply()
            }

            CaptureMode.TLR_FILM -> {
                _uiState.update {
                    it.copy(filterFamily = family, tlrPresetId = nextPreset.id)
                }
                prefs.edit().putString(KEY_TLR_PRESET, nextPreset.id).apply()
            }
        }
    }

    fun selectPreset(presetId: String) {
        val state = _uiState.value
        if (state.activePresetId == presetId) return
        val family = FilterCatalog.familyFor(state.mode, presetId)
        when (state.mode) {
            CaptureMode.DIGICAM -> {
                _uiState.update {
                    it.copy(digicamPresetId = presetId, filterFamily = family)
                }
                prefs.edit().putString(KEY_DIGICAM_PRESET, presetId).apply()
            }

            CaptureMode.INSTANT -> {
                _uiState.update {
                    it.copy(instantPresetId = presetId, filterFamily = family)
                }
                prefs.edit().putString(KEY_INSTANT_PRESET, presetId).apply()
            }

            CaptureMode.OLD_POLAROID -> {
                _uiState.update {
                    it.copy(polaroidPresetId = presetId, filterFamily = family)
                }
                prefs.edit().putString(KEY_POLAROID_PRESET, presetId).apply()
            }

            CaptureMode.LARGE_FORMAT -> {
                _uiState.update {
                    it.copy(largeFormatPresetId = presetId, filterFamily = family)
                }
                prefs.edit().putString(KEY_LARGE_FORMAT_PRESET, presetId).apply()
            }

            CaptureMode.TLR_FILM -> {
                _uiState.update {
                    it.copy(tlrPresetId = presetId, filterFamily = family)
                }
                prefs.edit().putString(KEY_TLR_PRESET, presetId).apply()
            }
        }
    }

    fun setPolaroidTargetMm(targetMm: Int) {
        if (targetMm !in PolaroidLayout.FOCAL_STEPS_MM) return
        val state = _uiState.value
        if (state.polaroidTargetMm == targetMm) return
        val targetLens = PolaroidOptics.chooseLens(state.lenses, targetMm)
            ?: state.selectedLens
        val lensChanged = targetLens != null &&
            targetLens.key != state.selectedLensKey
        _uiState.update {
            it.copy(
                polaroidTargetMm = targetMm,
                selectedLensKey = targetLens?.key ?: it.selectedLensKey,
                flashAvailable = targetLens?.flashAvailable ?: it.flashAvailable,
                flashMode = if (targetLens?.flashAvailable == false) {
                    FlashMode.OFF
                } else {
                    it.flashMode
                }
            )
        }
        prefs.edit().putInt(KEY_POLAROID_TARGET, targetMm).apply()
        if (lensChanged && targetLens != null) restartForLens(targetLens)
        if (targetLens != null && state.mode == CaptureMode.OLD_POLAROID) {
            controller.setZoomRatio(PolaroidOptics.zoomFor(targetLens, targetMm))
        }
    }

    fun setPolaroidFormat(format: PolaroidFormat) {
        if (_uiState.value.polaroidFormat == format) return
        _uiState.update { it.copy(polaroidFormat = format) }
        prefs.edit().putString(KEY_POLAROID_FORMAT, format.name).apply()
    }

    fun togglePolaroidFrame() {
        val next = !_uiState.value.polaroidFrameEnabled
        _uiState.update { it.copy(polaroidFrameEnabled = next) }
        prefs.edit().putBoolean(KEY_POLAROID_FRAME, next).apply()
    }

    fun setPlateTargetMm(targetMm: Int) {
        if (!PlateOptics.isValidTarget(targetMm)) return
        val state = _uiState.value
        if (state.plateTargetMm == targetMm) return
        val targetLens = PlateOptics.chooseLens(state.lenses, targetMm)
            ?: state.selectedLens
        val lensChanged = targetLens != null &&
            targetLens.key != state.selectedLensKey
        _uiState.update {
            it.copy(
                plateTargetMm = targetMm,
                selectedLensKey = targetLens?.key ?: it.selectedLensKey,
                flashAvailable = targetLens?.flashAvailable ?: it.flashAvailable,
                flashMode = if (targetLens?.flashAvailable == false) {
                    FlashMode.OFF
                } else {
                    it.flashMode
                }
            )
        }
        prefs.edit().putInt(KEY_PLATE_TARGET, targetMm).apply()
        if (lensChanged && targetLens != null) restartForLens(targetLens)
        if (targetLens != null && state.mode == CaptureMode.LARGE_FORMAT) {
            controller.setZoomRatio(PlateOptics.zoomFor(targetLens, targetMm))
        }
    }

    fun setPlateFormat(format: PlateFormat) {
        if (_uiState.value.plateFormat == format) return
        _uiState.update { it.copy(plateFormat = format) }
        prefs.edit().putString(KEY_PLATE_FORMAT, format.name).apply()
    }

    fun togglePlateGrid() {
        val next = !_uiState.value.plateGridEnabled
        _uiState.update { it.copy(plateGridEnabled = next) }
        prefs.edit().putBoolean(KEY_PLATE_GRID, next).apply()
    }

    fun setTlrFormat(format: TlrFormat) {
        if (_uiState.value.tlrFormat == format) return
        _uiState.update { it.copy(tlrFormat = format) }
        prefs.edit().putString(KEY_TLR_FORMAT, format.name).apply()
    }

    fun setTlrTargetMm(targetMm: Int) {
        if (targetMm !in TlrLayout.FOCAL_STEPS_MM) return
        val state = _uiState.value
        if (state.tlrTargetMm == targetMm) return
        val targetLens = TlrOptics.chooseLens(state.lenses, targetMm)
            ?: state.selectedLens
        val lensChanged = targetLens != null &&
            targetLens.key != state.selectedLensKey
        _uiState.update {
            it.copy(
                tlrTargetMm = targetMm,
                selectedLensKey = targetLens?.key ?: it.selectedLensKey,
                flashAvailable = targetLens?.flashAvailable ?: it.flashAvailable,
                flashMode = if (targetLens?.flashAvailable == false) {
                    FlashMode.OFF
                } else {
                    it.flashMode
                }
            )
        }
        prefs.edit().putInt(KEY_TLR_TARGET, targetMm).apply()
        if (lensChanged && targetLens != null) restartForLens(targetLens)
        if (targetLens != null && state.mode == CaptureMode.TLR_FILM &&
            !state.isFrontCamera
        ) {
            controller.setZoomRatio(TlrOptics.zoomFor(targetLens, targetMm))
        }
    }

    fun toggleTlrGrid() {
        val next = !_uiState.value.tlrGridEnabled
        _uiState.update { it.copy(tlrGridEnabled = next) }
        prefs.edit().putBoolean(KEY_TLR_GRID, next).apply()
    }

    fun toggleTlrLightLeak() {
        val next = !_uiState.value.tlrLightLeakEnabled
        _uiState.update { it.copy(tlrLightLeakEnabled = next) }
        prefs.edit().putBoolean(KEY_TLR_LEAK, next).apply()
    }

    fun toggleTlrPaperTexture() {
        val next = !_uiState.value.tlrPaperTextureEnabled
        _uiState.update { it.copy(tlrPaperTextureEnabled = next) }
        prefs.edit().putBoolean(KEY_TLR_PAPER, next).apply()
    }

    fun toggleInstantBrandWatermark() {
        val next = !_uiState.value.instantBrandWatermark
        _uiState.update { it.copy(instantBrandWatermark = next) }
        prefs.edit().putBoolean(KEY_INSTANT_BRAND, next).apply()
    }

    fun togglePolaroidBrandWatermark() {
        val next = !_uiState.value.polaroidBrandWatermark
        _uiState.update { it.copy(polaroidBrandWatermark = next) }
        prefs.edit().putBoolean(KEY_POLAROID_BRAND, next).apply()
    }

    fun setDateOverride(date: LocalDate?) {
        val epochDay = date?.toEpochDay()
        _uiState.update { it.copy(dateOverrideEpochDay = epochDay) }
        prefs.edit().apply {
            if (epochDay != null) putLong(KEY_DATE_OVERRIDE, epochDay)
            else remove(KEY_DATE_OVERRIDE)
        }.apply()
    }

    fun toggleDateStamp() {
        val next = !_uiState.value.dateStamp
        _uiState.update { it.copy(dateStamp = next) }
        prefs.edit().putBoolean(KEY_DATE_STAMP, next).apply()
    }

    fun capture(): Boolean {
        val state = _uiState.value
        if (!state.cameraPermission) {
            _uiState.update { it.copy(errorMessage = "Нет разрешения на камеру.") }
            return false
        }
        if (!state.cameraReady) {
            _uiState.update { it.copy(errorMessage = "Камера ещё не готова.") }
            return false
        }
        if (state.isCapturing) return false
        val lens = state.selectedLens ?: return false
        val now = System.currentTimeMillis()
        val captureInterval = if (state.mode == CaptureMode.TLR_FILM) {
            300L
        } else {
            450L
        }
        if (now - lastCaptureAt < captureInterval) return false
        lastCaptureAt = now

        val preset = state.activePreset
        val isPlate = state.mode == CaptureMode.LARGE_FORMAT
        val isTlr = state.mode == CaptureMode.TLR_FILM
        val effectiveFocal35 = when (state.mode) {
            CaptureMode.OLD_POLAROID ->
                PolaroidOptics.effectiveFocal(lens, state.polaroidTargetMm)
            CaptureMode.LARGE_FORMAT ->
                PlateOptics.effectiveFocal(lens, state.plateEffectiveTargetMm)
            CaptureMode.TLR_FILM ->
                TlrOptics.effectiveFocal(lens, state.tlrEffectiveTargetMm)
            else -> lens.focalLength35mm
        }
        val seed = if (isPlate || isTlr) state.shotSeed else 0
        val recipe = CaptureRecipe(
            mode = state.mode,
            presetName = preset.name,
            filter = state.renderSettings,
            dateStamp = state.dateStamp,
            focalLengthMm = lens.focalLengthMm,
            focalLength35mm = effectiveFocal35,
            polaroidFormat = state.polaroidFormat,
            polaroidFrameEnabled = state.polaroidFrameEnabled,
            plateFormat = state.plateFormat,
            tlrFormat = state.tlrFormat,
            shotSeed = seed,
            instantBrandWatermark = state.instantBrandWatermark,
            polaroidBrandWatermark = state.polaroidBrandWatermark,
            dateOverrideEpochDay = state.dateOverrideEpochDay
        )
        pendingRecipe = recipe
        pendingLens = lens
        _uiState.update {
            it.copy(
                isCapturing = true,
                errorMessage = null,
                shotSeed = if (isPlate || isTlr) {
                    LargeFormatMath.nextSeed(seed)
                } else {
                    0
                }
            )
        }
        controller.capture()
        return true
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun onPreviewSnapshot(bitmap: Bitmap) {
        _uiState.update { it.copy(filterPreview = bitmap) }
    }

    fun onRendererError(message: String) {
        cameraRequested = false
        requestedLensKey = null
        pendingRecipe = null
        pendingLens = null
        lastCaptureAt = 0L
        controller.stop()
        _uiState.update {
            it.copy(
                cameraReady = false,
                isSwitching = false,
                isCapturing = false,
                filterPreview = null,
                errorMessage = message
            )
        }
    }

    // ---------------------------------------------------------------------
    // Camera2 callbacks (background HandlerThread)
    // ---------------------------------------------------------------------

    override fun onCameraConfigured(lens: LensOption, preview: PreviewDimensions) {
        requestedLensKey = lens.key
        cameraRequested = true
        _uiState.update {
            it.copy(
                cameraReady = true,
                isSwitching = false,
                preview = preview,
                flashAvailable = lens.flashAvailable,
                selectedLensKey = if (it.selectedLensKey == null) lens.key else it.selectedLensKey,
                errorMessage = null
            )
        }
        val mode = _uiState.value.mode
        controller.setFlashMode(
            if (mode == CaptureMode.LARGE_FORMAT) FlashMode.OFF
            else _uiState.value.flashMode
        )
        if (mode == CaptureMode.OLD_POLAROID ||
            mode == CaptureMode.LARGE_FORMAT ||
            mode == CaptureMode.TLR_FILM
        ) {
            updateVintageZoom()
        }
    }

    override fun onCameraError(message: String, cause: Throwable?) {
        Log.e(TAG, message, cause)
        cameraRequested = false
        requestedLensKey = null
        pendingRecipe = null
        pendingLens = null
        lastCaptureAt = 0L
        _uiState.update {
            it.copy(
                cameraReady = false,
                isSwitching = false,
                isCapturing = false,
                filterPreview = null,
                errorMessage = message
            )
        }
    }

    override fun onJpegAvailable(frame: JpegFrame) {
        val recipe = pendingRecipe
        if (recipe == null) {
            // A late JPEG after timeout/close must not keep the shutter locked.
            _uiState.update { it.copy(isCapturing = false) }
            return
        }
        val lens = pendingLens ?: frame.lens
        pendingRecipe = null
        pendingLens = null
        _uiState.update {
            it.copy(isCapturing = false, savingCount = it.savingCount + 1)
        }

        viewModelScope.launch {
            val work: suspend () -> Unit = {
                try {
                    val bitmap = withContext(Dispatchers.Default) {
                        PhotoProcessor.process(
                            jpegBytes = frame.bytes,
                            lens = lens,
                            recipe = recipe,
                            capturedAtMillis = frame.capturedAtMillis,
                            context = app
                        )
                    }
                    val location = withContext(Dispatchers.Default) {
                        LocationProvider.lastKnown(app)
                    }
                    val uri = try {
                        PhotoSaver.save(
                            context = app,
                            bitmap = bitmap,
                            exifData = PhotoExifData(
                                capturedAtMillis = frame.capturedAtMillis,
                                lens = lens,
                                recipe = recipe,
                                width = bitmap.width,
                                height = bitmap.height
                            ),
                            latitude = location?.latitude,
                            longitude = location?.longitude
                        )
                    } finally {
                        bitmap.recycle()
                    }

                    val newest = frame.capturedAtMillis >= lastSavedCapturedAt
                    if (newest) {
                        lastSavedCapturedAt = frame.capturedAtMillis
                        prefs.edit().putString(KEY_LAST_PHOTO, uri.toString()).apply()
                    }
                    _uiState.update {
                        it.copy(
                            savingCount = (it.savingCount - 1).coerceAtLeast(0),
                            lastPhotoUri = if (newest) uri else it.lastPhotoUri,
                            shotCount = it.shotCount + 1,
                            errorMessage = null
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Photo processing failed", e)
                    _uiState.update {
                        it.copy(
                            savingCount = (it.savingCount - 1).coerceAtLeast(0),
                            errorMessage = "Не удалось сохранить снимок: ${e.message ?: "ошибка"}"
                        )
                    }
                } catch (e: OutOfMemoryError) {
                    _uiState.update {
                        it.copy(
                            savingCount = (it.savingCount - 1).coerceAtLeast(0),
                            errorMessage = "Недостаточно памяти для обработки кадра."
                        )
                    }
                }
            }

            if (recipe.mode == CaptureMode.LARGE_FORMAT ||
                recipe.mode == CaptureMode.TLR_FILM
            ) {
                plateMutex.withLock { work() }
            } else {
                work()
            }
        }
    }

    override fun onLensFallback(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    override fun onCaptureIssue(message: String) {
        lastCaptureAt = 0L
        pendingRecipe = null
        pendingLens = null
        _uiState.update { it.copy(isCapturing = false, errorMessage = message) }
    }

    override fun onCaptureCancelled() {
        lastCaptureAt = 0L
        pendingRecipe = null
        pendingLens = null
        _uiState.update { it.copy(isCapturing = false) }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun zoomForMode(state: CameraUiState, lens: LensOption): Float =
        when (state.mode) {
            CaptureMode.OLD_POLAROID ->
                PolaroidOptics.zoomFor(lens, state.polaroidTargetMm)
            CaptureMode.LARGE_FORMAT ->
                PlateOptics.zoomFor(lens, state.plateEffectiveTargetMm)
            CaptureMode.TLR_FILM ->
                TlrOptics.zoomFor(lens, state.tlrEffectiveTargetMm)
            else -> 1f
        }

    private fun presetIdForMode(state: CameraUiState, mode: CaptureMode): String =
        when (mode) {
            CaptureMode.DIGICAM -> state.digicamPresetId
            CaptureMode.INSTANT -> state.instantPresetId
            CaptureMode.OLD_POLAROID -> state.polaroidPresetId
            CaptureMode.LARGE_FORMAT -> state.largeFormatPresetId
            CaptureMode.TLR_FILM -> state.tlrPresetId
        }

    private fun updateVintageZoom() {
        val state = _uiState.value
        if (state.mode != CaptureMode.OLD_POLAROID &&
            state.mode != CaptureMode.LARGE_FORMAT &&
            state.mode != CaptureMode.TLR_FILM
        ) {
            return
        }
        val lens = state.selectedLens ?: return
        controller.setZoomRatio(zoomForMode(state, lens))
    }

    private fun applyInventory(inventory: CameraInventory) {
        val current = _uiState.value
        val facing = when {
            inventory.lensesFor(current.facing).isNotEmpty() -> current.facing
            inventory.back.isNotEmpty() -> LensFacing.BACK
            inventory.front.isNotEmpty() -> LensFacing.FRONT
            else -> current.facing
        }
        val lenses = inventory.lensesFor(facing)
        val default = when (current.mode) {
            CaptureMode.OLD_POLAROID ->
                PolaroidOptics.chooseLens(lenses, current.polaroidTargetMm)
            CaptureMode.LARGE_FORMAT ->
                PlateOptics.chooseLens(
                    lenses,
                    if (facing == LensFacing.FRONT) FrontOptics.TARGET_MM
                    else current.plateTargetMm
                )
            CaptureMode.TLR_FILM ->
                TlrOptics.chooseLens(
                    lenses,
                    if (facing == LensFacing.FRONT) FrontOptics.TARGET_MM
                    else TlrLayout.TARGET_MM
                )
            else -> inventory.defaultFor(facing)
        } ?: lenses.firstOrNull()
        _uiState.update {
            it.copy(
                inventory = inventory,
                isDiscovering = false,
                facing = facing,
                lenses = lenses,
                selectedLensKey = default?.key,
                flashAvailable = default?.flashAvailable == true,
                flashMode = if (default?.flashAvailable == true) savedFlash else FlashMode.OFF
            )
        }
        if (lenses.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Камеры не найдены.") }
        } else {
            if (default != null &&
                (current.mode == CaptureMode.OLD_POLAROID ||
                    current.mode == CaptureMode.LARGE_FORMAT ||
                    current.mode == CaptureMode.TLR_FILM)
            ) {
                controller.setZoomRatio(
                    zoomForMode(
                        current.copy(facing = facing, selectedLensKey = default.key),
                        default
                    )
                )
            }
            maybeStartCamera(force = true)
        }
    }

    override fun onCleared() {
        controller.shutdown()
        super.onCleared()
    }

    companion object {
        private const val TAG = "CameraViewModel"
        private const val PREFS = "retro_snap_prefs"
        private const val KEY_MODE = "mode"
        private const val KEY_DIGICAM_PRESET = "digicam_preset"
        private const val KEY_INSTANT_PRESET = "instant_preset"
        private const val KEY_POLAROID_PRESET = "polaroid_preset"
        private const val KEY_POLAROID_TARGET = "polaroid_target_mm"
        private const val KEY_POLAROID_FORMAT = "polaroid_format"
        private const val KEY_POLAROID_FRAME = "polaroid_frame"
        private const val KEY_LARGE_FORMAT_PRESET = "large_format_preset"
        private const val KEY_PLATE_TARGET = "plate_target_mm"
        private const val KEY_PLATE_FORMAT = "plate_format"
        private const val KEY_PLATE_GRID = "plate_grid"
        private const val KEY_TLR_PRESET = "tlr_preset"
        private const val KEY_TLR_FORMAT = "tlr_format"
        private const val KEY_TLR_TARGET = "tlr_target_mm"
        private const val KEY_TLR_GRID = "tlr_grid"
        private const val KEY_TLR_LEAK = "tlr_leak"
        private const val KEY_TLR_PAPER = "tlr_paper"
        private const val KEY_INSTANT_BRAND = "instant_brand"
        private const val KEY_POLAROID_BRAND = "polaroid_brand"
        private const val KEY_DATE_OVERRIDE = "date_override_epoch_day"
        private const val KEY_DATE_STAMP = "date_stamp"
        private const val KEY_FLASH = "flash"
        private const val KEY_LAST_PHOTO = "last_photo"
    }
}
