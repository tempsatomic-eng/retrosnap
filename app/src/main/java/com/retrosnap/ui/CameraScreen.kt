package com.retrosnap.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Surface
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrosnap.BuildConfig
import com.retrosnap.update.UpdateChecker
import com.retrosnap.update.UpdateInfo
import androidx.lifecycle.viewmodel.compose.viewModel
import com.retrosnap.R
import com.retrosnap.camera.Camera2Controller
import com.retrosnap.gl.FilterAtlasFrame
import com.retrosnap.gl.GlesCameraPreview
import com.retrosnap.model.CaptureDates
import com.retrosnap.model.CaptureMode
import com.retrosnap.model.FilmPreset
import com.retrosnap.model.FilterSettings
import com.retrosnap.model.FilterFamily
import com.retrosnap.model.FlashMode
import com.retrosnap.model.LensFacing
import com.retrosnap.model.LensOption
import com.retrosnap.model.PlateOptics
import com.retrosnap.model.PolaroidFormat
import com.retrosnap.model.TlrFormat
import com.retrosnap.model.TlrOptics
import java.time.LocalDate
import java.time.ZoneId
import com.retrosnap.ui.theme.RetroPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.pow

@Composable
fun CameraRoute(viewModel: CameraViewModel = viewModel()) {
    val context = LocalContext.current
    val activity = context.findActivity()
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var cameraGranted by remember {
        mutableStateOf(context.hasPermission(Manifest.permission.CAMERA))
    }
    var storageGranted by remember { mutableStateOf(context.hasStoragePermission()) }
    var pendingCapture by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

    LaunchedEffect(Unit) {
        updateInfo = UpdateChecker.checkIfDue(context)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val camera = result[Manifest.permission.CAMERA]
            ?: context.hasPermission(Manifest.permission.CAMERA)
        val storage = result[Manifest.permission.WRITE_EXTERNAL_STORAGE]
            ?: context.hasStoragePermission()
        cameraGranted = camera
        storageGranted = storage
        viewModel.onCameraPermission(camera)
        viewModel.onStoragePermission(storage)
    }

    val launchPermissions: () -> Unit = {
        permissionLauncher.launch(requiredPermissions())
    }

    LaunchedEffect(Unit) {
        if (!cameraGranted) {
            launchPermissions()
        } else {
            viewModel.onCameraPermission(true)
            viewModel.onStoragePermission(storageGranted)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val camera = context.hasPermission(Manifest.permission.CAMERA)
                    val storage = context.hasStoragePermission()
                    cameraGranted = camera
                    storageGranted = storage
                    viewModel.onCameraPermission(camera)
                    viewModel.onStoragePermission(storage)
                    viewModel.onResumed()
                }

                Lifecycle.Event.ON_PAUSE -> viewModel.onPaused()
                Lifecycle.Event.ON_STOP -> viewModel.onStopped()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.onCameraPermission(cameraGranted)
            viewModel.onStoragePermission(storageGranted)
            viewModel.onResumed()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.onStopped()
        }
    }

    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    LaunchedEffect(configuration.orientation) {
        viewModel.onDisplayRotationChanged(context.displayRotation())
    }

    LaunchedEffect(pendingCapture, state.cameraReady, storageGranted, cameraGranted) {
        if (pendingCapture && state.cameraReady && storageGranted && cameraGranted) {
            pendingCapture = false
            viewModel.capture()
        }
    }

    if (activity != null) {
        DisposableEffect(activity) {
            val controller = androidx.core.view.WindowCompat.getInsetsController(
                activity.window,
                activity.window.decorView
            )
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    CameraScreen(
        state = state,
        cameraPermission = cameraGranted,
        onCameraSurfaceReady = { surface, setBufferSize ->
            viewModel.onPreviewTargetReady(
                Camera2Controller.PreviewTarget(surface, setBufferSize)
            )
        },
        onCameraSurfaceReleased = viewModel::onPreviewTargetReleased,
        onRendererError = viewModel::onRendererError,
        onPreviewSnapshot = viewModel::onPreviewSnapshot,
        onFlipCamera = {
            viewModel.selectFacing(
                if (state.facing == LensFacing.BACK) LensFacing.FRONT else LensFacing.BACK
            )
        },
        onCycleFlash = viewModel::cycleFlash,
        onToggleDate = viewModel::toggleDateStamp,
        onLensSelected = viewModel::selectLens,
        onFilterFamilySelected = viewModel::selectFilterFamily,
        onPolaroidTargetSelected = viewModel::setPolaroidTargetMm,
        onPolaroidFormatSelected = viewModel::setPolaroidFormat,
        onTogglePolaroidFrame = viewModel::togglePolaroidFrame,
        onPlateTargetSelected = viewModel::setPlateTargetMm,
        onPlateFormatSelected = viewModel::setPlateFormat,
        onTogglePlateGrid = viewModel::togglePlateGrid,
        onTlrFormatSelected = viewModel::setTlrFormat,
        onTlrTargetSelected = viewModel::setTlrTargetMm,
        onToggleTlrGrid = viewModel::toggleTlrGrid,
        onToggleTlrLeak = viewModel::toggleTlrLightLeak,
        onToggleTlrPaper = viewModel::toggleTlrPaperTexture,
        onToggleInstantBrand = viewModel::toggleInstantBrandWatermark,
        onTogglePolaroidBrand = viewModel::togglePolaroidBrandWatermark,
        onDateOverride = viewModel::setDateOverride,
        onModeSelected = viewModel::setMode,
        onPresetSelected = viewModel::selectPreset,
        onCapture = {
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && !storageGranted) {
                pendingCapture = true
                permissionLauncher.launch(
                    arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                )
                false
            } else {
                viewModel.capture()
            }
        },
        onDismissError = viewModel::dismissError,
        onRequestPermission = launchPermissions,
        onOpenSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
            )
        }
    )

    updateInfo?.let { update ->
        UpdateDialog(
            update = update,
            currentVersion = BuildConfig.VERSION_NAME,
            onDismiss = {
                UpdateChecker.dismiss(context, update.version)
                updateInfo = null
            }
        )
    }
}

@Composable
private fun CameraScreen(
    state: CameraUiState,
    cameraPermission: Boolean,
    onCameraSurfaceReady: (Surface, (Int, Int) -> Unit) -> Unit,
    onCameraSurfaceReleased: () -> Unit,
    onRendererError: (String) -> Unit,
    onPreviewSnapshot: (Bitmap) -> Unit,
    onFlipCamera: () -> Unit,
    onCycleFlash: () -> Unit,
    onToggleDate: () -> Unit,
    onLensSelected: (LensOption) -> Unit,
    onFilterFamilySelected: (FilterFamily) -> Unit,
    onPolaroidTargetSelected: (Int) -> Unit,
    onPolaroidFormatSelected: (PolaroidFormat) -> Unit,
    onTogglePolaroidFrame: () -> Unit,
    onPlateTargetSelected: (Int) -> Unit,
    onPlateFormatSelected: (com.retrosnap.model.PlateFormat) -> Unit,
    onTogglePlateGrid: () -> Unit,
    onTlrFormatSelected: (TlrFormat) -> Unit,
    onTlrTargetSelected: (Int) -> Unit,
    onToggleTlrGrid: () -> Unit,
    onToggleTlrLeak: () -> Unit,
    onToggleTlrPaper: () -> Unit,
    onToggleInstantBrand: () -> Unit,
    onTogglePolaroidBrand: () -> Unit,
    onDateOverride: (LocalDate?) -> Unit,
    onModeSelected: (CaptureMode) -> Unit,
    onPresetSelected: (String) -> Unit,
    onCapture: () -> Boolean,
    onDismissError: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val watermarkMillis = remember(state.dateOverrideEpochDay) {
        state.dateOverrideEpochDay?.let { epochDay ->
            LocalDate.ofEpochDay(epochDay)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        } ?: System.currentTimeMillis()
    }
    val dateText = remember(state.mode, state.dateOverrideEpochDay) {
        CaptureDates.format(state.mode, watermarkMillis)
    }
    var datePickerOpen by remember { mutableStateOf(false) }
    val accent = when (state.mode) {
        CaptureMode.DIGICAM -> RetroPalette.Amber
        CaptureMode.INSTANT -> RetroPalette.Mint
        CaptureMode.OLD_POLAROID -> RetroPalette.PolaroidAccent
        CaptureMode.LARGE_FORMAT -> RetroPalette.PlateBrass
        CaptureMode.TLR_FILM -> RetroPalette.TlrChrome
    }

    var showPhoto by remember { mutableStateOf(false) }
    var polaroidImageBounds by remember { mutableStateOf<Rect?>(null) }
    var plateImageBounds by remember { mutableStateOf<Rect?>(null) }
    var tlrImageBounds by remember { mutableStateOf<Rect?>(null) }
    var instantImageBounds by remember { mutableStateOf<Rect?>(null) }
    var instantHoleBounds by remember { mutableStateOf<Rect?>(null) }
    var previewContentBounds by remember { mutableStateOf<Rect?>(null) }
    var digicamImageBounds by remember { mutableStateOf<Rect?>(null) }
    var previewBounds by remember { mutableStateOf<Rect?>(null) }
    var previewView by remember { mutableStateOf<GlesCameraPreview?>(null) }
    val filterAtlasState = remember { mutableStateOf<FilterAtlasFrame?>(null) }
    val plateShots = remember { mutableStateListOf<LargeFormatShot>() }
    var plateShotId by remember { mutableLongStateOf(0L) }
    val tlrShots = remember { mutableStateListOf<TlrShot>() }
    var tlrShotId by remember { mutableLongStateOf(0L) }
    val fastShots = remember { mutableStateListOf<FastShot>() }
    var fastShotId by remember { mutableLongStateOf(0L) }
    var galleryBounds by remember { mutableStateOf<Rect?>(null) }
    var polaroidTrigger by remember { mutableIntStateOf(0) }
    var polaroidShotSpec by remember { mutableStateOf<PolaroidShotSpec?>(null) }
    var polaroidTempThumbnail by remember { mutableStateOf<PolaroidTempThumbnail?>(null) }
    val scope = rememberCoroutineScope()
    val shutterFlash = remember { androidx.compose.animation.core.Animatable(0f) }
    val haptics = LocalHapticFeedback.current
    val flashAlpha by shutterFlash.asState()

    LaunchedEffect(state.mode, state.polaroidFormat) {
        if (state.mode != CaptureMode.OLD_POLAROID) {
            polaroidImageBounds = null
            polaroidTrigger = 0
            polaroidShotSpec = null
            polaroidTempThumbnail = null
        }
        if (state.mode != CaptureMode.LARGE_FORMAT) {
            plateImageBounds = null
            plateShots.clear()
        }
        if (state.mode != CaptureMode.TLR_FILM) {
            tlrImageBounds = null
            tlrShots.clear()
        }
        if (state.mode != CaptureMode.INSTANT) {
            instantImageBounds = null
            instantHoleBounds = null
        }
        if (state.mode != CaptureMode.DIGICAM &&
            state.mode != CaptureMode.INSTANT
        ) {
            fastShots.clear()
        }
        previewView?.setShake(0f, 0f)
    }

    LaunchedEffect(state.mode) {
        // A flight belongs to the mode that produced it. Switching DIGICAM <->
        // INSTANT must not replay a stale DIGICAM card under INSTANT chrome.
        fastShots.clear()
        if (state.mode != CaptureMode.INSTANT) {
            instantImageBounds = null
            instantHoleBounds = null
        }
    }

    LaunchedEffect(previewContentBounds, state.preview?.contentRotationDegrees) {
        val bounds = previewContentBounds ?: return@LaunchedEffect
        val aspect = digicamAspect(state.preview?.contentRotationDegrees ?: 90)
        val frame = digitalFrameRect(bounds, aspect)
        if (digicamImageBounds != frame) {
            digicamImageBounds = frame
        }
    }

    LaunchedEffect(state.errorMessage) {
        if (state.errorMessage != null) {
            // A failed capture must not leave a phantom card flying over the UI.
            fastShots.clear()
            plateShots.clear()
            tlrShots.clear()
            polaroidTrigger = 0
            polaroidShotSpec = null
            previewView?.setShake(0f, 0f)
        }
    }

    LaunchedEffect(state.lastPhotoUri) {
        if (state.lastPhotoUri != null) {
            polaroidTempThumbnail = null
        }
    }

    LaunchedEffect(
        polaroidTempThumbnail,
        state.isCapturing,
        state.savingCount,
        state.errorMessage
    ) {
        if (polaroidTempThumbnail != null &&
            !state.isCapturing &&
            state.savingCount == 0
        ) {
            polaroidTempThumbnail = null
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                polaroidTrigger = 0
                polaroidShotSpec = null
                polaroidTempThumbnail = null
                plateShots.clear()
                plateImageBounds = null
                tlrShots.clear()
                tlrImageBounds = null
                instantImageBounds = null
                instantHoleBounds = null
                fastShots.clear()
                previewView?.setShake(0f, 0f)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.lastPhotoUri) {
        if (state.lastPhotoUri == null) showPhoto = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RetroPalette.Ink)
    ) {
        if (cameraPermission) {
            AndroidView(
                factory = { context ->
                    GlesCameraPreview(context).apply {
                        setSurfaceListener(object : GlesCameraPreview.SurfaceListener {
                            override fun onCameraSurfaceReady(
                                surface: Surface,
                                setBufferSize: (Int, Int) -> Unit
                            ) {
                                onCameraSurfaceReady(surface, setBufferSize)
                            }

                            override fun onCameraSurfaceReleased() {
                                onCameraSurfaceReleased()
                            }

                            override fun onRendererError(message: String) {
                                onRendererError(message)
                            }

                            override fun onPreviewSnapshot(bitmap: Bitmap) {
                                onPreviewSnapshot(bitmap)
                            }

                            override fun onFilterAtlas(frame: FilterAtlasFrame) {
                                // State is read only inside FilterStrip, so a
                                // 5 fps atlas update does not recompose the
                                // whole CameraScreen / viewfinder tree.
                                filterAtlasState.value = frame
                            }
                        })
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInRoot()
                        val rect = Rect(
                            bounds.left.toInt(),
                            bounds.top.toInt(),
                            bounds.right.toInt(),
                            bounds.bottom.toInt()
                        )
                        if (previewBounds != rect) {
                            previewBounds = rect
                        }
                    },
                update = { preview ->
                    previewView = preview
                    preview.setFilterSettings(state.renderSettings)
                    // Variant B: static cards for the strip, live GPU cell
                    // only for the currently selected filter.
                    preview.setFilterAtlasSpecs(
                        specs = listOf(state.renderSettings),
                        ids = listOf(state.activePresetId)
                    )
                    preview.setShotSeed(state.shotSeed)
                    preview.setSnapshotAspect(
                        when (state.mode) {
                            CaptureMode.LARGE_FORMAT -> state.plateFormat.imageAspect
                            CaptureMode.TLR_FILM -> state.tlrFormat.imageAspect
                            CaptureMode.DIGICAM -> digicamAspect(
                                state.preview?.contentRotationDegrees ?: 90
                            )
                            else -> 1f
                        }
                    )
                    preview.setPreviewTransform(
                        contentRotationDegrees = state.preview?.contentRotationDegrees ?: 0,
                        displayCorrectionDegrees = state.preview?.displayCorrectionDegrees ?: 0
                    )
                    preview.setFramingRect(
                        when (state.mode) {
                            CaptureMode.OLD_POLAROID ->
                                polaroidImageBounds?.relativeTo(previewBounds)
                            CaptureMode.LARGE_FORMAT ->
                                plateImageBounds?.relativeTo(previewBounds)
                            CaptureMode.TLR_FILM ->
                                tlrImageBounds?.relativeTo(previewBounds)
                            CaptureMode.INSTANT ->
                                instantHoleBounds?.relativeTo(previewBounds)
                            CaptureMode.DIGICAM ->
                                digicamImageBounds?.relativeTo(previewBounds)
                            else -> null
                        }
                    )
                }
            )

            if (state.mode != CaptureMode.LARGE_FORMAT &&
                state.mode != CaptureMode.TLR_FILM
            ) {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(190.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.76f),
                                0.55f to Color.Black.copy(alpha = 0.28f),
                                1f to Color.Transparent
                            )
                        )
                )
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(460.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.22f to Color.Black.copy(alpha = 0.18f),
                                0.52f to Color.Black.copy(alpha = 0.64f),
                                0.78f to Color.Black.copy(alpha = 0.90f),
                                1f to Color.Black.copy(alpha = 0.97f)
                            )
                        )
                )
            } else if (state.mode == CaptureMode.LARGE_FORMAT) {
                GroundGlassBackdrop(window = plateImageBounds)
            } else {
                TlrHoodBackdrop(window = tlrImageBounds)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                TopBar(
                    state = state,
                    accent = accent,
                    showFlashPill = state.mode != CaptureMode.LARGE_FORMAT,
                    showDatePill = true,
                    onCycleFlash = onCycleFlash,
                    onToggleDate = onToggleDate
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .onGloballyPositioned { coordinates ->
                            val b = coordinates.boundsInRoot()
                            val rect = Rect(
                                b.left.toInt(),
                                b.top.toInt(),
                                b.right.toInt(),
                                b.bottom.toInt()
                            )
                            if (previewContentBounds != rect) {
                                previewContentBounds = rect
                            }
                        }
                ) {
                    when (state.mode) {
                        CaptureMode.INSTANT -> InstantFrameOverlay(
                            dateStamp = state.dateStamp,
                            dateText = dateText,
                            brandWatermark = state.instantBrandWatermark,
                            onDateClick = { datePickerOpen = true },
                            onFrameBounds = { bounds ->
                                if (instantImageBounds != bounds) {
                                    instantImageBounds = bounds
                                }
                            },
                            onImageWindowBounds = { bounds ->
                                if (instantHoleBounds != bounds) {
                                    instantHoleBounds = bounds
                                }
                            }
                        )

                        CaptureMode.OLD_POLAROID -> PolaroidViewfinderOverlay(
                            format = state.polaroidFormat,
                            frameEnabled = state.polaroidFrameEnabled,
                            dateStamp = state.dateStamp,
                            dateText = dateText,
                            brandWatermark = state.polaroidBrandWatermark,
                            onDateClick = { datePickerOpen = true },
                            onImageWindowBounds = { bounds ->
                                if (polaroidImageBounds != bounds) {
                                    polaroidImageBounds = bounds
                                }
                            }
                        )

                        CaptureMode.LARGE_FORMAT -> LargeFormatViewfinderOverlay(
                            sheet = state.plateFormat,
                            gridEnabled = state.plateGridEnabled,
                            dateStamp = state.dateStamp,
                            dateText = dateText,
                            onDateClick = { datePickerOpen = true },
                            onWindowBounds = { bounds ->
                                if (plateImageBounds != bounds) {
                                    plateImageBounds = bounds
                                }
                            }
                        )

                        CaptureMode.TLR_FILM -> TlrViewfinderOverlay(
                            format = state.tlrFormat,
                            gridEnabled = state.tlrGridEnabled,
                            dateStamp = state.dateStamp,
                            dateText = dateText,
                            onDateClick = { datePickerOpen = true },
                            onWindowBounds = { bounds ->
                                if (tlrImageBounds != bounds) {
                                    tlrImageBounds = bounds
                                }
                            }
                        )

                        CaptureMode.DIGICAM -> if (state.dateStamp) {
                            val density = LocalDensity.current
                            val content = previewContentBounds
                            val frame = digicamImageBounds
                            val endPad = if (content != null && frame != null) {
                                with(density) {
                                    (content.right - frame.right).coerceAtLeast(0).toDp() +
                                        14.dp
                                }
                            } else {
                                20.dp
                            }
                            val bottomPad = if (content != null && frame != null) {
                                with(density) {
                                    (content.bottom - frame.bottom).coerceAtLeast(0).toDp() +
                                        10.dp
                                }
                            } else {
                                8.dp
                            }
                            DateStampOverlay(
                                dateText = dateText,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = endPad, bottom = bottomPad),
                                onDateClick = { datePickerOpen = true }
                            )
                        }
                    }

                    if (state.isSwitching ||
                        (state.cameraReady.not() &&
                            !state.isDiscovering &&
                            state.errorMessage == null)
                    ) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = accent.copy(alpha = 0.8f),
                                strokeWidth = 1.5.dp
                            )
                            if (state.isSwitching) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "СМЕНА ОБЪЕКТИВА",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RetroPalette.CreamAlpha70
                                )
                            }
                        }
                    }
                }

                BottomControls(
                    state = state,
                    filterAtlasState = filterAtlasState,
                    tempThumbnail = polaroidTempThumbnail,
                    accent = accent,
                    onLensSelected = onLensSelected,
                    onFilterFamilySelected = onFilterFamilySelected,
                    onPolaroidTargetSelected = onPolaroidTargetSelected,
                    onPolaroidFormatSelected = onPolaroidFormatSelected,
                    onTogglePolaroidFrame = onTogglePolaroidFrame,
                    onPlateTargetSelected = onPlateTargetSelected,
                    onPlateFormatSelected = onPlateFormatSelected,
                    onTogglePlateGrid = onTogglePlateGrid,
                    onTlrFormatSelected = onTlrFormatSelected,
                    onTlrTargetSelected = onTlrTargetSelected,
                    onToggleTlrGrid = onToggleTlrGrid,
                    onToggleTlrLeak = onToggleTlrLeak,
                    onToggleTlrPaper = onToggleTlrPaper,
                    onToggleInstantBrand = onToggleInstantBrand,
                    onTogglePolaroidBrand = onTogglePolaroidBrand,
                    onModeSelected = onModeSelected,
                    onPresetSelected = onPresetSelected,
                    onFlipCamera = onFlipCamera,
                    onGalleryBounds = { galleryBounds = it },
                    onCapture = {
                        val accepted = if (state.cameraReady && !state.isCapturing) {
                            onCapture()
                        } else {
                            false
                        }
                        if (accepted) {
                            haptics.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
                            )
                            // Freeze the frame the user actually saw. The
                            // bounded wait is one shutter only; if the GL
                            // snapshot is unavailable we fall back to the
                            // latest background snapshot.
                            val frozen = previewView?.snapshotNow()
                                ?: state.filterPreview
                            val isPolaroid = state.mode == CaptureMode.OLD_POLAROID
                            val isPlate = state.mode == CaptureMode.LARGE_FORMAT
                            val isTlr = state.mode == CaptureMode.TLR_FILM
                            val isInstant = state.mode == CaptureMode.INSTANT
                            val isDigital = state.mode == CaptureMode.DIGICAM
                            if (isPolaroid) {
                                polaroidShotSpec = PolaroidShotSpec(
                                    image = frozen,
                                    settings = state.renderSettings,
                                    format = state.polaroidFormat,
                                    frameEnabled = state.polaroidFrameEnabled,
                                    dateStamp = state.dateStamp,
                                    dateText = dateText,
                                    showBrand = state.polaroidBrandWatermark
                                )
                                polaroidTrigger++
                            } else if (isPlate) {
                                val shot = LargeFormatShot(
                                    id = ++plateShotId,
                                    image = frozen,
                                    settings = state.renderSettings,
                                    sheet = state.plateFormat,
                                    windowBounds = plateImageBounds,
                                    galleryBounds = galleryBounds,
                                    effectiveFocalMm = state.selectedLens?.let {
                                        PlateOptics.effectiveFocal(
                                            it,
                                            state.plateEffectiveTargetMm
                                        )
                                    } ?: state.plateTargetMm,
                                    dateStamp = state.dateStamp,
                                    dateText = dateText
                                )
                                if (plateShots.size >= 2) {
                                    plateShots.removeAt(0)
                                }
                                plateShots.add(shot)
                            } else if (isTlr) {
                                val shot = TlrShot(
                                    id = ++tlrShotId,
                                    image = frozen,
                                    settings = state.renderSettings,
                                    format = state.tlrFormat,
                                    windowBounds = tlrImageBounds,
                                    galleryBounds = galleryBounds,
                                    effectiveFocalMm = state.selectedLens?.let {
                                        TlrOptics.effectiveFocal(
                                            it,
                                            state.tlrEffectiveTargetMm
                                        )
                                    } ?: com.retrosnap.model.TlrLayout.TARGET_MM,
                                    dateStamp = state.dateStamp,
                                    dateText = dateText
                                )
                                if (tlrShots.size >= 4) {
                                    tlrShots.removeAt(0)
                                }
                                tlrShots.add(shot)
                            } else if (isDigital || isInstant) {
                                val start = if (isInstant) {
                                    instantImageBounds
                                } else {
                                    digicamImageBounds
                                }
                                val shot = FastShot(
                                    id = ++fastShotId,
                                    image = frozen,
                                    settings = state.renderSettings,
                                    style = if (isInstant) {
                                        FastShotStyle.INSTANT
                                    } else {
                                        FastShotStyle.DIGICAM
                                    },
                                    startBounds = start,
                                    galleryBounds = galleryBounds,
                                    dateStamp = state.dateStamp,
                                    dateText = dateText,
                                    showBrand = state.instantBrandWatermark
                                )
                                if (fastShots.size >= 2) {
                                    fastShots.removeAt(0)
                                }
                                fastShots.add(shot)
                            }
                            if (!isPlate) {
                                scope.launch {
                                    when {
                                        isTlr -> {
                                            shutterFlash.snapTo(0.52f)
                                            shutterFlash.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(110)
                                            )
                                        }
                                        isPolaroid -> {
                                            shutterFlash.snapTo(0.92f)
                                            shutterFlash.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(170)
                                            )
                                        }
                                        isInstant -> {
                                            shutterFlash.snapTo(0.55f)
                                            shutterFlash.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(130)
                                            )
                                        }
                                        isDigital -> {
                                            shutterFlash.snapTo(0.45f)
                                            shutterFlash.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(90)
                                            )
                                        }
                                        else -> {
                                            shutterFlash.snapTo(0.72f)
                                            shutterFlash.animateTo(
                                                targetValue = 0f,
                                                animationSpec = tween(280)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        accepted
                    },
                    onOpenLastPhoto = {
                        showPhoto = state.lastPhotoUri != null
                    }
                )
            }

            if (state.mode == CaptureMode.OLD_POLAROID) {
                polaroidShotSpec?.let { shot ->
                    PolaroidCaptureOverlay(
                        trigger = polaroidTrigger,
                        spec = shot,
                        startBounds = polaroidImageBounds,
                        galleryBounds = galleryBounds,
                        onFlyFinished = {
                            if (state.isCapturing || state.savingCount > 0) {
                                shot.image?.let { preview ->
                                    polaroidTempThumbnail = PolaroidTempThumbnail(
                                        image = preview,
                                        settings = shot.settings
                                    )
                                }
                            }
                        }
                    )
                }
            }

            if (state.mode == CaptureMode.LARGE_FORMAT) {
                plateShots.toList().forEach { shot ->
                    key(shot.id) {
                        LargeFormatCaptureOverlay(
                            shot = shot,
                            onShake = { dx, dy -> previewView?.setShake(dx, dy) },
                            onExtract = {
                                haptics.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove
                                )
                            },
                            onFlyFinished = {
                                if (state.isCapturing || state.savingCount > 0) {
                                    shot.image?.let { preview ->
                                        polaroidTempThumbnail = PolaroidTempThumbnail(
                                            image = preview,
                                            settings = shot.settings
                                        )
                                    }
                                }
                                plateShots.removeAll { it.id == shot.id }
                            }
                        )
                    }
                }
            }

            if (state.mode == CaptureMode.DIGICAM ||
                state.mode == CaptureMode.INSTANT
            ) {
                fastShots.toList().forEach { shot ->
                    key(shot.id) {
                        FastCaptureOverlay(
                            shot = shot,
                            onFlyFinished = {
                                if (state.isCapturing || state.savingCount > 0) {
                                    shot.image?.let { preview ->
                                        polaroidTempThumbnail = PolaroidTempThumbnail(
                                            image = preview,
                                            settings = shot.settings,
                                            instantFrame = shot.style == FastShotStyle.INSTANT
                                        )
                                    }
                                }
                                fastShots.removeAll { it.id == shot.id }
                            }
                        )
                    }
                }
            }

            if (state.mode == CaptureMode.TLR_FILM) {
                tlrShots.toList().forEach { shot ->
                    key(shot.id) {
                        TlrCaptureOverlay(
                            shot = shot,
                            onShake = { dx, dy -> previewView?.setShake(dx, dy) },
                            onFlyFinished = {
                                if (state.isCapturing || state.savingCount > 0) {
                                    shot.image?.let { preview ->
                                        polaroidTempThumbnail = PolaroidTempThumbnail(
                                            image = preview,
                                            settings = shot.settings
                                        )
                                    }
                                }
                                tlrShots.removeAll { it.id == shot.id }
                            }
                        )
                    }
                }
            }

            if (flashAlpha > 0.001f &&
                state.mode != CaptureMode.LARGE_FORMAT
            ) {
                val flashColor = when (state.mode) {
                    CaptureMode.OLD_POLAROID -> Color(0xFFFFE7C2)
                    CaptureMode.TLR_FILM -> Color(0xFFFFF6E8)
                    CaptureMode.DIGICAM -> Color(0xFFFFF2D8)
                    CaptureMode.INSTANT -> Color(0xFFF4FFF6)
                    else -> Color.White
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(flashColor.copy(alpha = flashAlpha))
                )
            }

            AnimatedVisibility(
                visible = state.errorMessage != null,
                enter = fadeIn() + slideInVertically { -it / 3 },
                exit = fadeOut() + slideOutVertically { -it / 3 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp, start = 20.dp, end = 20.dp)
            ) {
                ErrorBanner(
                    message = state.errorMessage.orEmpty(),
                    onDismiss = onDismissError
                )
            }

            if (showPhoto) {
                state.lastPhotoUri?.let { uri ->
                    PhotoViewer(uri = uri, onClose = { showPhoto = false })
                }
            }

            if (datePickerOpen) {
                DateWatermarkPicker(
                    mode = state.mode,
                    initialDate = state.dateOverrideEpochDay?.let(LocalDate::ofEpochDay)
                        ?: LocalDate.now(),
                    onApply = { date ->
                        onDateOverride(date)
                        datePickerOpen = false
                    },
                    onDismiss = { datePickerOpen = false }
                )
            }
        } else {
            PermissionScreen(
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenSettings
            )
        }
    }
}

@Composable
private fun TopBar(
    state: CameraUiState,
    accent: Color,
    showFlashPill: Boolean,
    showDatePill: Boolean,
    onCycleFlash: () -> Unit,
    onToggleDate: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "RETROSNAP",
                maxLines = 1,
                overflow = TextOverflow.Clip,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 14.sp,
                    letterSpacing = 3.2.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = RetroPalette.Cream.copy(alpha = 0.94f)
            )
            Spacer(Modifier.width(5.dp))
            Box(
                Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showFlashPill) {
                FlashPill(
                    mode = state.flashMode,
                    enabled = state.flashAvailable && !state.isCapturing,
                    onClick = onCycleFlash
                )
            }
            if (showDatePill) {
                DatePill(
                    enabled = state.dateStamp,
                    onClick = onToggleDate
                )
            }
        }
    }
}

@Composable
private fun FlashPill(
    mode: FlashMode,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val icon = when (mode) {
        FlashMode.AUTO -> Icons.Filled.FlashAuto
        FlashMode.ON -> Icons.Filled.FlashOn
        FlashMode.OFF -> Icons.Filled.FlashOff
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.38f))
            .clickable(enabled = enabled) { onClick() }
            .alpha(if (enabled) 1f else 0.38f)
            .padding(horizontal = 7.dp, vertical = 5.dp)
            .semantics {
                contentDescription = "Вспышка: ${flashWord(mode)}"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RetroPalette.Cream.copy(alpha = 0.92f),
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(3.dp))
        Text(
            text = flashWord(mode),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                letterSpacing = 0.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = RetroPalette.Cream.copy(alpha = 0.88f)
        )
    }
}

@Composable
private fun DatePill(
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = if (enabled) 0.40f else 0.28f))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .semantics {
                contentDescription = if (enabled) {
                    "Штамп даты включён. Нажмите, чтобы выключить"
                } else {
                    "Штамп даты выключен. Нажмите, чтобы включить"
                }
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(
                    if (enabled) RetroPalette.DateOrange else RetroPalette.CreamAlpha25
                )
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (enabled) "DATE ON" else "DATE OFF",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                letterSpacing = 0.4.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (enabled) RetroPalette.DateOrange else RetroPalette.CreamAlpha70
        )
    }
}

@Composable
private fun BottomControls(
    state: CameraUiState,
    filterAtlasState: State<FilterAtlasFrame?>,
    tempThumbnail: PolaroidTempThumbnail?,
    accent: Color,
    onLensSelected: (LensOption) -> Unit,
    onFilterFamilySelected: (FilterFamily) -> Unit,
    onPolaroidTargetSelected: (Int) -> Unit,
    onPolaroidFormatSelected: (PolaroidFormat) -> Unit,
    onTogglePolaroidFrame: () -> Unit,
    onPlateTargetSelected: (Int) -> Unit,
    onPlateFormatSelected: (com.retrosnap.model.PlateFormat) -> Unit,
    onTogglePlateGrid: () -> Unit,
    onTlrFormatSelected: (TlrFormat) -> Unit,
    onTlrTargetSelected: (Int) -> Unit,
    onToggleTlrGrid: () -> Unit,
    onToggleTlrLeak: () -> Unit,
    onToggleTlrPaper: () -> Unit,
    onToggleInstantBrand: () -> Unit,
    onTogglePolaroidBrand: () -> Unit,
    onModeSelected: (CaptureMode) -> Unit,
    onPresetSelected: (String) -> Unit,
    onFlipCamera: () -> Unit,
    onGalleryBounds: (Rect) -> Unit,
    onCapture: () -> Boolean,
    onOpenLastPhoto: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 8.dp)
    ) {
        CameraMetaRow(state = state, accent = accent)
        Spacer(Modifier.height(7.dp))

        // Native lens/magnification chips are available in every mode that
        // has a lens inventory, including PLATE/TLR/POLAROID. PLATE/TLR front
        // keeps the fixed 35 mm lock requested earlier.
        if ((state.mode == CaptureMode.LARGE_FORMAT ||
                state.mode == CaptureMode.TLR_FILM) &&
            state.isFrontCamera
        ) {
            FrontFocalPill(
                actualMm = state.selectedLens?.let { lens ->
                    if (state.mode == CaptureMode.LARGE_FORMAT) {
                        PlateOptics.effectiveFocal(
                            lens,
                            com.retrosnap.model.FrontOptics.TARGET_MM
                        )
                    } else {
                        TlrOptics.effectiveFocal(
                            lens,
                            com.retrosnap.model.FrontOptics.TARGET_MM
                        )
                    }
                } ?: com.retrosnap.model.FrontOptics.TARGET_MM,
                accent = accent
            )
            Spacer(Modifier.height(12.dp))
        } else if (state.mode == CaptureMode.DIGICAM ||
            state.mode == CaptureMode.INSTANT
        ) {
            LensSelector(
                lenses = state.lenses,
                selectedKey = state.selectedLens?.key,
                accent = accent,
                enabled = !state.isSwitching && !state.isCapturing,
                onSelected = onLensSelected
            )
            Spacer(Modifier.height(12.dp))
        }

        when (state.mode) {
            CaptureMode.OLD_POLAROID -> {
                PolaroidFocalSelector(
                    selectedMm = state.polaroidTargetMm,
                    accent = accent,
                    enabled = !state.isSwitching && !state.isCapturing,
                    onSelected = onPolaroidTargetSelected
                )
                Spacer(Modifier.height(12.dp))
            }

            CaptureMode.LARGE_FORMAT -> if (!state.isFrontCamera) {
                LargeFormatFocalSelector(
                    targetMm = state.plateTargetMm,
                    actualMm = state.selectedLens?.let {
                        PlateOptics.effectiveFocal(it, state.plateEffectiveTargetMm)
                    } ?: state.plateTargetMm,
                    accent = accent,
                    enabled = !state.isSwitching && !state.isCapturing,
                    onSelected = onPlateTargetSelected
                )
                Spacer(Modifier.height(12.dp))
            }

            CaptureMode.TLR_FILM -> if (!state.isFrontCamera) {
                TlrFocalSelector(
                    targetMm = state.tlrTargetMm,
                    actualMm = state.selectedLens?.let {
                        TlrOptics.effectiveFocal(it, state.tlrEffectiveTargetMm)
                    } ?: state.tlrEffectiveTargetMm,
                    accent = accent,
                    enabled = !state.isSwitching && !state.isCapturing,
                    onSelected = onTlrTargetSelected
                )
                Spacer(Modifier.height(12.dp))
            }

            else -> Unit
        }

        ModeSwitcher(
            mode = state.mode,
            accent = accent,
            enabled = !state.isCapturing && !state.isSwitching,
            onModeSelected = onModeSelected
        )
        Spacer(Modifier.height(8.dp))

        when (state.mode) {
            CaptureMode.DIGICAM -> {
                FilterFamilyTabs(
                    families = state.families,
                    selected = state.filterFamily,
                    accent = accent,
                    onSelected = onFilterFamilySelected
                )
                Spacer(Modifier.height(7.dp))
            }

            CaptureMode.OLD_POLAROID -> {
                PolaroidOptionsRow(
                    format = state.polaroidFormat,
                    frameEnabled = state.polaroidFrameEnabled,
                    brandWatermark = state.polaroidBrandWatermark,
                    accent = accent,
                    enabled = !state.isSwitching && !state.isCapturing,
                    onFormat = onPolaroidFormatSelected,
                    onToggleFrame = onTogglePolaroidFrame,
                    onToggleBrand = onTogglePolaroidBrand
                )
                Spacer(Modifier.height(7.dp))
            }

            CaptureMode.LARGE_FORMAT -> {
                LargeFormatOptionsRow(
                    sheet = state.plateFormat,
                    gridEnabled = state.plateGridEnabled,
                    accent = accent,
                    enabled = !state.isSwitching && !state.isCapturing,
                    onSheet = onPlateFormatSelected,
                    onToggleGrid = onTogglePlateGrid
                )
                Spacer(Modifier.height(7.dp))
            }

            CaptureMode.TLR_FILM -> {
                TlrOptionsRow(
                    format = state.tlrFormat,
                    gridEnabled = state.tlrGridEnabled,
                    lightLeakEnabled = state.tlrLightLeakEnabled,
                    paperEnabled = state.tlrPaperTextureEnabled,
                    accent = accent,
                    enabled = !state.isSwitching && !state.isCapturing,
                    onFormat = onTlrFormatSelected,
                    onToggleGrid = onToggleTlrGrid,
                    onToggleLeak = onToggleTlrLeak,
                    onTogglePaper = onToggleTlrPaper
                )
                Spacer(Modifier.height(7.dp))
            }

            CaptureMode.INSTANT -> {
                InstantOptionsRow(
                    brandEnabled = state.instantBrandWatermark,
                    accent = accent,
                    enabled = !state.isSwitching && !state.isCapturing,
                    onToggleBrand = onToggleInstantBrand
                )
                Spacer(Modifier.height(7.dp))
            }
        }

        FilterStrip(
            presets = state.presets,
            selectedId = state.activePresetId,
            filterAtlasState = filterAtlasState,
            accent = accent,
            onSelected = onPresetSelected
        )
        Spacer(Modifier.height(2.dp))

        CaptureRow(
            state = state,
            accent = accent,
            tempThumbnail = tempThumbnail,
            onFlipCamera = onFlipCamera,
            onGalleryBounds = onGalleryBounds,
            onCapture = onCapture,
            onOpenLastPhoto = onOpenLastPhoto
        )
    }
}

private fun digicamAspect(contentRotationDegrees: Int): Float =
    if (contentRotationDegrees % 180 == 0) 4f / 3f else 3f / 4f

private fun digitalFrameRect(bounds: Rect, aspect: Float): Rect {
    val w = minOf(bounds.width().toFloat(), bounds.height() * aspect)
    val h = w / aspect
    val cx = bounds.exactCenterX()
    val cy = bounds.exactCenterY()
    return Rect(
        (cx - w / 2f).toInt(),
        (cy - h / 2f).toInt(),
        (cx + w / 2f).toInt(),
        (cy + h / 2f).toInt()
    )
}

@Composable
private fun FrontFocalPill(
    actualMm: Int,
    accent: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .semantics {
                contentDescription = "Фронтальная камера, $actualMm миллиметров"
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$actualMm MM",
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp
            ),
            color = accent
        )
    }
}

@Composable
private fun CameraMetaRow(
    state: CameraUiState,
    accent: Color
) {
    val counter = state.shotCount.toString().padStart(2, '0')
    val rightText = when (state.mode) {
        CaptureMode.DIGICAM -> "FRAME $counter"
        CaptureMode.INSTANT -> "1:1 · PACK $counter"
        CaptureMode.OLD_POLAROID -> "FRAME $counter"
        CaptureMode.LARGE_FORMAT -> "${state.plateFormat.label} · PLATE $counter"
        CaptureMode.TLR_FILM -> "${state.tlrFormat.label} · TLR $counter"
    }
    val facingBase = if (state.facing == LensFacing.BACK) "REAR" else "FRONT"
    val facingText = if (state.mode == CaptureMode.TLR_FILM) {
        val target = state.tlrEffectiveTargetMm
        val focal = state.selectedLens?.let {
            TlrOptics.effectiveFocal(it, target)
        } ?: target
        val prefix = if (focal == target) "" else "≈"
        "$facingBase · $prefix$focal MM"
    } else {
        facingBase
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MetaPill(text = facingText)
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.32f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = rightText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.2.sp,
                    letterSpacing = 0.7.sp
                ),
                color = RetroPalette.CreamAlpha70
            )
        }
    }
}

@Composable
private fun MetaPill(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.32f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 8.2.sp,
            letterSpacing = 0.7.sp
        ),
        color = RetroPalette.CreamAlpha70
    )
}

@Composable
private fun LensSelector(
    lenses: List<LensOption>,
    selectedKey: String?,
    accent: Color,
    enabled: Boolean,
    onSelected: (LensOption) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        lenses.forEach { lens ->
            key(lens.key) {
                LensChip(
                    lens = lens,
                    selected = lens.key == selectedKey,
                    accent = accent,
                    enabled = enabled,
                    onClick = { onSelected(lens) }
                )
            }
        }
    }
}

@Composable
private fun LensChip(
    lens: LensOption,
    selected: Boolean,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    // Deliberately not animated: on a lens switch the old accent must disappear
    // on the very next frame. Cross-fading fill and text used to leave both the
    // old outline and the label visually mixed for a moment.
    val background = if (selected) accent else Color(0xF0161513)
    val foreground = if (selected) RetroPalette.Ink else RetroPalette.Cream
    val secondary = if (selected) RetroPalette.Ink.copy(alpha = 0.72f)
    else RetroPalette.Cream.copy(alpha = 0.84f)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .semantics {
                contentDescription =
                    "Объектив ${lens.zoomLabel}, ${lens.focalLength35mm} мм" +
                        if (selected) ", выбран" else ""
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = lens.zoomLabel,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp
                ),
                color = foreground
            )
            Text(
                text = "${lens.focalLength35mm} mm",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 7.5.sp,
                    letterSpacing = 0.35.sp,
                    lineHeight = 9.sp
                ),
                color = secondary
            )
        }
    }
}

@Composable
private fun ModeSwitcher(
    mode: CaptureMode,
    accent: Color,
    enabled: Boolean,
    onModeSelected: (CaptureMode) -> Unit
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.40f))
                .padding(3.dp)
        ) {
            ModeSegment(
                label = "DIGICAM",
                selected = mode == CaptureMode.DIGICAM,
                accent = accent,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = { onModeSelected(CaptureMode.DIGICAM) }
            )
            ModeSegment(
                label = "INSTANT",
                selected = mode == CaptureMode.INSTANT,
                accent = accent,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = { onModeSelected(CaptureMode.INSTANT) }
            )
            ModeSegment(
                label = "POLAROID",
                selected = mode == CaptureMode.OLD_POLAROID,
                accent = accent,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = { onModeSelected(CaptureMode.OLD_POLAROID) }
            )
            ModeSegment(
                label = "PLATE",
                selected = mode == CaptureMode.LARGE_FORMAT,
                accent = accent,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = { onModeSelected(CaptureMode.LARGE_FORMAT) }
            )
            ModeSegment(
                label = "TLR",
                selected = mode == CaptureMode.TLR_FILM,
                accent = accent,
                enabled = enabled,
                modifier = Modifier.weight(1f),
                onClick = { onModeSelected(CaptureMode.TLR_FILM) }
            )
        }
    }
}

@Composable
private fun ModeSegment(
    label: String,
    selected: Boolean,
    accent: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val compactFont = LocalDensity.current.fontScale > 1.3f
    val background by animateColorAsState(
        targetValue = if (selected) accent else Color.Transparent,
        animationSpec = tween(220),
        label = "modeBackground"
    )
    val foreground by animateColorAsState(
        targetValue = if (selected) RetroPalette.Ink else RetroPalette.CreamAlpha70,
        animationSpec = tween(220),
        label = "modeForeground"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(enabled = enabled) { onClick() }
            .alpha(if (enabled) 1f else 0.55f)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = if (compactFont) 6.4.sp else 7.1.sp,
                letterSpacing = if (compactFont) 0.15.sp else 0.35.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            color = foreground
        )
    }
}

@Composable
private fun FilterFamilyTabs(
    families: List<FilterFamily>,
    selected: FilterFamily,
    accent: Color,
    onSelected: (FilterFamily) -> Unit
) {
    if (families.size <= 1) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        families.forEach { family ->
            val active = family == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) accent.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { onSelected(family) }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .semantics {
                        contentDescription = "Группа фильтров ${family.label}"
                    }
            ) {
                Text(
                    text = family.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.2.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                    ),
                    color = if (active) accent else RetroPalette.CreamAlpha70
                )
            }
        }
    }
}

@Composable
private fun FilterStrip(
    presets: List<FilmPreset>,
    selectedId: String,
    filterAtlasState: State<FilterAtlasFrame?>,
    accent: Color,
    onSelected: (String) -> Unit
) {
    val filterAtlas = filterAtlasState.value
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(presets, key = { it.id }) { preset ->
            FilterCard(
                preset = preset,
                selected = preset.id == selectedId,
                filterAtlas = filterAtlas,
                accent = accent,
                onClick = { onSelected(preset.id) }
            )
        }
    }
}

@Composable
private fun FilterCard(
    preset: FilmPreset,
    selected: Boolean,
    filterAtlas: FilterAtlasFrame? = null,
    accent: Color,
    onClick: () -> Unit
) {
    val previewRes = remember(preset.id) { filterPreviewRes(preset.id) }
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.035f else 1f,
        animationSpec = tween(180),
        label = "filterScale"
    )
    val shape = RoundedCornerShape(7.dp)
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = FontFamily.SansSerif,
        fontSize = 6.8.sp,
        lineHeight = 8.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        textAlign = TextAlign.Center,
        shadow = Shadow(
            color = Color.Black.copy(alpha = 0.9f),
            offset = Offset(0f, 1f),
            blurRadius = 2f
        )
    )

    Column(
        modifier = Modifier
            .width(66.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable { onClick() }
            .semantics {
                contentDescription =
                    "${preset.name}. ${preset.character}${if (selected) ". Выбран" else ""}"
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(shape)
                .background(RetroPalette.SoftBlack)
        ) {
            val atlasImage = remember(filterAtlas) {
                filterAtlas?.bitmap?.asImageBitmap()
            }
            val atlasIndex = filterAtlas?.ids?.indexOf(preset.id)?.takeIf { it >= 0 }
            if (atlasImage != null && atlasIndex != null) {
                Canvas(Modifier.fillMaxSize()) {
                    val column = atlasIndex % filterAtlas.columns
                    val row = atlasIndex / filterAtlas.columns
                    drawImage(
                        image = atlasImage,
                        srcOffset = IntOffset(
                            column * filterAtlas.cellSize,
                            row * filterAtlas.cellSize
                        ),
                        srcSize = IntSize(
                            filterAtlas.cellSize,
                            filterAtlas.cellSize
                        ),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(
                            size.width.toInt(),
                            size.height.toInt()
                        ),
                        filterQuality = FilterQuality.Low
                    )
                }
            } else {
                Image(
                    painter = painterResource(previewRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(2.dp, accent, shape)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = RetroPalette.Ink,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = preset.shortName,
            style = labelStyle,
            color = if (selected) RetroPalette.Cream else RetroPalette.Cream.copy(alpha = 0.72f),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun CaptureRow(
    state: CameraUiState,
    accent: Color,
    tempThumbnail: PolaroidTempThumbnail?,
    onFlipCamera: () -> Unit,
    onGalleryBounds: (Rect) -> Unit,
    onCapture: () -> Boolean,
    onOpenLastPhoto: () -> Unit
) {
    val enabled = state.cameraReady && !state.isCapturing
    val canFlip = state.hasFrontCamera &&
        state.hasBackCamera &&
        !state.isSwitching &&
        !state.isCapturing
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
    ) {
        LastPhotoThumbnail(
            uri = state.lastPhotoUri,
            tempThumbnail = tempThumbnail,
            saving = state.savingCount > 0,
            onBounds = onGalleryBounds,
            onClick = onOpenLastPhoto,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 22.dp)
        )

        ShutterButton(
            enabled = enabled,
            capturing = state.isCapturing,
            accent = accent,
            onClick = { onCapture() },
            modifier = Modifier.align(Alignment.Center)
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 22.dp)
                .size(54.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(enabled = canFlip) { onFlipCamera() }
                .alpha(if (canFlip) 1f else 0.38f)
                .semantics { contentDescription = "Сменить камеру" },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Cameraswitch,
                contentDescription = null,
                tint = RetroPalette.Cream,
                modifier = Modifier.size(23.dp)
            )
        }
    }
}

@Composable
private fun ShutterButton(
    enabled: Boolean,
    capturing: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val innerSize by animateDpAsState(
        targetValue = if (pressed) 51.dp else 59.dp,
        label = "shutterInner"
    )
    Box(
        modifier = modifier
            .size(76.dp)
            .alpha(if (enabled || capturing) 1f else 0.42f)
            .clip(CircleShape)
            .border(
                width = 2.5.dp,
                color = accent.copy(alpha = 0.95f),
                shape = CircleShape
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .semantics { contentDescription = "Спуск затвора" },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(innerSize)
                .clip(CircleShape)
                .background(RetroPalette.Cream),
            contentAlignment = Alignment.Center
        ) {
            if (capturing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(21.dp),
                    color = RetroPalette.Ink,
                    strokeWidth = 2.dp
                )
            }
        }
    }
}

@Composable
private fun LastPhotoThumbnail(
    uri: Uri?,
    tempThumbnail: PolaroidTempThumbnail?,
    saving: Boolean,
    onBounds: (Rect) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bitmap by rememberUriBitmap(uri, maxSize = 220)
    val tempFilter = remember(tempThumbnail?.settings) {
        tempThumbnail?.settings?.let { previewColorFilter(it) }
    }
    Box(
        modifier = modifier
            .size(54.dp)
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInRoot()
                onBounds(
                    Rect(
                        bounds.left.toInt(),
                        bounds.top.toInt(),
                        bounds.right.toInt(),
                        bounds.bottom.toInt()
                    )
                )
            }
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(enabled = uri != null) { onClick() }
            .semantics {
                contentDescription = if (uri == null) {
                    "Нет последнего снимка"
                } else {
                    "Открыть последний снимок"
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val temp = tempThumbnail?.image
        val loaded = bitmap
        if (temp != null) {
            if (tempThumbnail?.instantFrame == true) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(RetroPalette.InstantPaper)
                ) {
                    Image(
                        bitmap = temp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = tempFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 3.6.dp, top = 2.4.dp, end = 3.6.dp, bottom = 4.8.dp)
                    )
                }
            } else {
                Image(
                    bitmap = temp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = tempFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Filled.PhotoCamera,
                contentDescription = null,
                tint = RetroPalette.CreamAlpha45,
                modifier = Modifier.size(20.dp)
            )
        }
        if (saving) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(3.dp)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(9.dp),
                    color = RetroPalette.Cream,
                    strokeWidth = 1.2.dp
                )
            }
        }
    }
}

@Composable
private fun DateStampOverlay(
    dateText: String,
    modifier: Modifier = Modifier,
    onDateClick: () -> Unit = {}
) {
    Text(
        text = dateText,
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(Color.Black.copy(alpha = 0.18f))
            .clickable(onClick = onDateClick)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelLarge.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            letterSpacing = 0.7.sp,
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.85f),
                offset = Offset(0f, 1.5f),
                blurRadius = 3f
            )
        ),
        color = RetroPalette.DateOrange
    )
}

@Composable
private fun InstantFrameOverlay(
    dateStamp: Boolean,
    dateText: String,
    brandWatermark: Boolean,
    onDateClick: () -> Unit = {},
    onFrameBounds: (Rect) -> Unit,
    onImageWindowBounds: (Rect) -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        val side = minOf(maxWidth, maxHeight)
        if (side <= 0.dp) return@BoxWithConstraints

        // The camera is already clipped to the inner 86.5% hole by
        // setFramingRect; this hood hides the rest of the full-screen preview
        // so INSTANT is cropped to the physical print, not just paper-drawn.
        val left = (maxWidth - side) / 2f
        val top = (maxHeight - side) / 2f
        Canvas(Modifier.fillMaxSize()) {
            val l = left.toPx()
            val t = top.toPx()
            val r = l + side.toPx()
            val b = t + side.toPx()
            val mask = Color.Black.copy(alpha = 0.82f)
            drawRect(mask, topLeft = Offset.Zero, size = Size(size.width, t))
            drawRect(mask, topLeft = Offset(0f, t), size = Size(l, (b - t).coerceAtLeast(0f)))
            drawRect(mask, topLeft = Offset(r, t), size = Size((size.width - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))
            drawRect(mask, topLeft = Offset(0f, b), size = Size(size.width, (size.height - b).coerceAtLeast(0f)))
        }

        Box(
            modifier = Modifier
                .size(side)
                .onGloballyPositioned { coordinates ->
                    val b = coordinates.boundsInRoot()
                    val outer = Rect(
                        b.left.toInt(),
                        b.top.toInt(),
                        b.right.toInt(),
                        b.bottom.toInt()
                    )
                    onFrameBounds(outer)
                    onImageWindowBounds(
                        Rect(
                            (b.left + b.width * 0.0675f).toInt(),
                            (b.top + b.height * 0.045f).toInt(),
                            (b.right - b.width * 0.0675f).toInt(),
                            (b.bottom - b.height * 0.09f).toInt()
                        )
                    )
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val sideBorder = size.width * 0.0675f
                val topBorder = size.height * 0.045f
                val bottomBorder = size.height * 0.09f
                val paper = RetroPalette.InstantPaper

                drawRect(
                    color = paper,
                    topLeft = Offset.Zero,
                    size = Size(size.width, topBorder)
                )
                drawRect(
                    color = paper,
                    topLeft = Offset(0f, topBorder),
                    size = Size(sideBorder, size.height - topBorder)
                )
                drawRect(
                    color = paper,
                    topLeft = Offset(size.width - sideBorder, topBorder),
                    size = Size(sideBorder, size.height - topBorder)
                )
                drawRect(
                    color = paper,
                    topLeft = Offset(0f, size.height - bottomBorder),
                    size = Size(size.width, bottomBorder)
                )
                drawRect(
                    color = Color.Black.copy(alpha = 0.14f),
                    topLeft = Offset.Zero,
                    size = size,
                    style = Stroke(width = 1f)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = side * 0.0675f,
                        end = side * 0.0675f,
                        bottom = side * 0.030f
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                if (brandWatermark) {
                    Text(
                        text = "Instax",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.5.sp,
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = RetroPalette.InstantInk
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Text(
                    text = if (dateStamp) dateText else "",
                    modifier = Modifier
                        .clickable(enabled = dateStamp, onClick = onDateClick)
                        .padding(3.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 7.5.sp,
                        letterSpacing = 0.5.sp
                    ),
                    color = RetroPalette.InstantInk.copy(alpha = if (dateStamp) 0.86f else 0.48f)
                )
            }
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        color = Color(0xEE171310),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RetroPalette.CreamAlpha25)
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 11.dp, bottom = 11.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodySmall,
                color = RetroPalette.Cream
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Закрыть",
                    tint = RetroPalette.CreamAlpha70,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionScreen(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF101714), RetroPalette.Ink)
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 32.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .border(1.dp, RetroPalette.Mint.copy(alpha = 0.30f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoCamera,
                    contentDescription = null,
                    tint = RetroPalette.Mint,
                    modifier = Modifier.size(38.dp)
                )
            }
            Spacer(Modifier.height(26.dp))
            Text(
                text = "RETROSNAP",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    letterSpacing = 5.sp
                ),
                color = RetroPalette.Cream
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Аналоговая эстетика. Полностью офлайн.\nДля съёмки нужен доступ к камере.",
                style = MaterialTheme.typography.bodyMedium,
                color = RetroPalette.CreamAlpha70,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(30.dp))
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RetroPalette.Mint,
                    contentColor = RetroPalette.Ink
                ),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "РАЗРЕШИТЬ КАМЕРУ",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                )
            }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onOpenSettings) {
                Text(
                    text = "Настройки приложения",
                    style = MaterialTheme.typography.bodySmall,
                    color = RetroPalette.CreamAlpha45
                )
            }
        }
    }
}

@Composable
private fun PhotoViewer(uri: Uri, onClose: () -> Unit) {
    val context = LocalContext.current
    val bitmap by rememberUriBitmap(uri, maxSize = 2200)
    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = "Снимок RetroSnap",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 54.dp)
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(24.dp),
                color = RetroPalette.CreamAlpha70,
                strokeWidth = 1.5.dp
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Закрыть",
                    tint = RetroPalette.Cream
                )
            }
            IconButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Поделиться снимком"))
                }
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Поделиться",
                    tint = RetroPalette.Cream
                )
            }
        }
    }
}

@android.annotation.SuppressLint("ProduceStateDoesNotAssignValue")
@Composable
private fun rememberUriBitmap(uri: Uri?, maxSize: Int): State<Bitmap?> {
    val context = LocalContext.current
    val state = produceState<Bitmap?>(initialValue = null, uri, maxSize) {
        value = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) { loadSampledBitmap(context, uri, maxSize) }
        }
    }
    return state
}

private fun loadSampledBitmap(context: Context, uri: Uri, maxSize: Int): Bitmap? {
    val resolver = context.contentResolver
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    } catch (e: Exception) {
        null
    }
}

internal fun previewColorFilter(settings: FilterSettings): ColorFilter {
    val exposure = 2f.pow(settings.exposure)
    val gain = floatArrayOf(
        exposure * (1f + settings.warmth * 0.20f), 0f, 0f, 0f, 0f,
        0f, exposure * (1f + settings.tint * 0.10f), 0f, 0f, 0f,
        0f, 0f, exposure * (1f - settings.warmth * 0.18f), 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )
    var matrix = gain

    val contrast = settings.contrast * (1f - settings.fade * 0.26f)
    val offset = (
        0.5f * (1f - settings.contrast) + settings.fade * 0.115f
    ) * 255f
    val contrastMatrix = floatArrayOf(
        contrast, 0f, 0f, 0f, offset,
        0f, contrast, 0f, 0f, offset,
        0f, 0f, contrast, 0f, offset,
        0f, 0f, 0f, 1f, 0f
    )
    matrix = multiplyColorMatrices(contrastMatrix, matrix)
    matrix = multiplyColorMatrices(
        saturationMatrix(
            saturation = settings.saturation,
            orthoMix = settings.orthoMix,
            monochrome = settings.monochrome
        ),
        matrix
    )
    if (settings.sepia > 0.001f) {
        matrix = multiplyColorMatrices(
            mixColorMatrices(identityMatrix(), sepiaMatrix(), settings.sepia),
            matrix
        )
    }
    if (settings.crossProcess > 0.001f) {
        val cross = floatArrayOf(
            1.06f, 0.02f, 0.02f, 0f, 4f,
            0.02f, 0.98f, 0.0f, 0f, 0f,
            0.0f, 0.03f, 1.10f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f
        )
        matrix = mixColorMatrices(
            matrix,
            multiplyColorMatrices(cross, matrix),
            settings.crossProcess
        )
    }
    if (settings.cyanotype > 0.001f) {
        val lr = 0.2126f
        val lg = 0.7152f
        val lb = 0.0722f
        val cyan = floatArrayOf(
            0.08f * lr, 0.08f * lg, 0.08f * lb, 0f, 5f,
            0.45f * lr, 0.45f * lg, 0.45f * lb, 0f, 15f,
            0.72f * lr, 0.72f * lg, 0.72f * lb, 0f, 25f,
            0f, 0f, 0f, 1f, 0f
        )
        matrix = mixColorMatrices(
            matrix,
            multiplyColorMatrices(cyan, matrix),
            settings.cyanotype
        )
    }
    if (settings.autochrome > 0.001f) {
        val pastel = floatArrayOf(
            1.02f, 0.02f, 0.0f, 0f, 6f,
            0.01f, 0.99f, 0.01f, 0f, 3f,
            0.02f, 0.01f, 0.96f, 0f, 2f,
            0f, 0f, 0f, 1f, 0f
        )
        matrix = mixColorMatrices(
            matrix,
            multiplyColorMatrices(pastel, matrix),
            settings.autochrome
        )
    }
    return ColorFilter.colorMatrix(ColorMatrix(matrix))
}

private fun identityMatrix(): FloatArray = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f
)

private fun multiplyColorMatrices(a: FloatArray, b: FloatArray): FloatArray {
    val result = FloatArray(20)
    for (row in 0 until 4) {
        for (column in 0 until 5) {
            var value = 0f
            for (k in 0 until 4) {
                value += a[row * 5 + k] * b[k * 5 + column]
            }
            if (column == 4) {
                value += a[row * 5 + 4]
            }
            result[row * 5 + column] = value
        }
    }
    return result
}

private fun saturationMatrix(
    saturation: Float,
    orthoMix: Float,
    monochrome: Float
): FloatArray {
    val lr = 0.2126f + (0.05f - 0.2126f) * orthoMix
    val lg = 0.7152f + (0.62f - 0.7152f) * orthoMix
    val lb = 0.0722f + (0.33f - 0.0722f) * orthoMix
    val s = (saturation * (1f - monochrome)).coerceIn(0f, 2f)
    return floatArrayOf(
        lr + (1f - lr) * s, lg - lg * s, lb - lb * s, 0f, 0f,
        lr - lr * s, lg + (1f - lg) * s, lb - lb * s, 0f, 0f,
        lr - lr * s, lg - lg * s, lb + (1f - lb) * s, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )
}

private fun sepiaMatrix(): FloatArray = floatArrayOf(
    0.393f, 0.769f, 0.189f, 0f, 0f,
    0.349f, 0.686f, 0.168f, 0f, 0f,
    0.272f, 0.534f, 0.131f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f
)

private fun mixColorMatrices(a: FloatArray, b: FloatArray, amount: Float): FloatArray {
    val t = amount.coerceIn(0f, 1f)
    return FloatArray(20) { index ->
        a[index] * (1f - t) + b[index] * t
    }
}

private fun Rect.relativeTo(parent: Rect?): Rect? {
    if (parent == null || parent.width() <= 0 || parent.height() <= 0) return null
    val left = this.left - parent.left
    val top = this.top - parent.top
    val right = this.right - parent.left
    val bottom = this.bottom - parent.top
    if (right <= left || bottom <= top) return null
    return Rect(left, top, right, bottom)
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.hasStoragePermission(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
        hasPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)

private fun requiredPermissions(): Array<String> {
    val permissions = mutableListOf(Manifest.permission.CAMERA)
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
        permissions += Manifest.permission.WRITE_EXTERNAL_STORAGE
    }
    return permissions.toTypedArray()
}

private fun Context.displayRotation(): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        display?.rotation ?: Surface.ROTATION_0
    } else {
        @Suppress("DEPRECATION")
        (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay?.rotation
            ?: Surface.ROTATION_0
    }
}

private fun flashWord(mode: FlashMode): String = when (mode) {
    FlashMode.AUTO -> "AUTO"
    FlashMode.ON -> "ON"
    FlashMode.OFF -> "OFF"
}
