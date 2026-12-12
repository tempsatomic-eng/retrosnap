package com.retrosnap.camera

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureFailure
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.hardware.camera2.params.StreamConfigurationMap
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import android.view.Surface
import com.retrosnap.model.FlashMode
import com.retrosnap.model.JpegFrame
import com.retrosnap.model.LensFacing
import com.retrosnap.model.LensOption
import com.retrosnap.model.PreviewDimensions
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Owns Camera2 lifecycle on a dedicated HandlerThread.
 *
 * Every public entry point is serialized on that thread, which is the simplest
 * way to avoid the classic "session closed while opening" race. The GL preview
 * owns the Surface; this controller never releases it.
 */
class Camera2Controller(
    context: Context,
    private val listener: Listener
) {

    interface Listener {
        fun onCameraConfigured(lens: LensOption, preview: PreviewDimensions)
        fun onCameraError(message: String, cause: Throwable? = null)
        fun onJpegAvailable(frame: JpegFrame)
        fun onLensFallback(message: String)
        fun onCaptureIssue(message: String)
        fun onCaptureCancelled()
    }

    class PreviewTarget(
        val surface: Surface,
        val setBufferSize: (width: Int, height: Int) -> Unit
    )

    private val appContext = context.applicationContext
    private val cameraManager = appContext.getSystemService(CameraManager::class.java)
    private val cameraThread = HandlerThread("RetroSnap-Camera2").apply { start() }
    private val cameraHandler = Handler(cameraThread.looper)

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var previewTarget: PreviewTarget? = null
    private var activeLens: LensOption? = null
    private var desiredLens: LensOption? = null
    private var characteristics: CameraCharacteristics? = null
    private var displayRotation = Surface.ROTATION_0
    private var flashMode = FlashMode.AUTO
    private var active = false
    private var cameraReady = false
    private var capturePending = false
    private var usePhysicalRequest = false
    private var fallbackZoom = 1f
    private var userZoom = 1f
    private var physicalFallbackNotified = false
    private var generation = 0

    private val captureTimeout = Runnable {
        if (capturePending) {
            capturePending = false
            listener.onCaptureIssue("Камера не вернула кадр. Попробуйте ещё раз.")
        }
    }

    fun start(lens: LensOption, target: PreviewTarget, displayRotation: Int) {
        cameraHandler.post {
            this.active = true
            this.previewTarget = target
            this.desiredLens = lens
            this.displayRotation = displayRotation
            openInternal(lens)
        }
    }

    fun stop() {
        cameraHandler.post {
            active = false
            closeInternal()
            previewTarget = null
        }
    }

    fun switchLens(lens: LensOption) {
        cameraHandler.post {
            desiredLens = lens
            if (active) openInternal(lens)
        }
    }

    fun setFlashMode(mode: FlashMode) {
        cameraHandler.post {
            flashMode = mode
            refreshRepeatingRequest()
        }
    }

    /**
     * Digital zoom for the current optical module. Used by the old-Polaroid
     * mode to reach its ~40 mm-e lens without switching to a different sensor.
     */
    fun setZoomRatio(ratio: Float) {
        cameraHandler.post {
            val normalized = ratio.coerceIn(1f, 10f)
            if (kotlin.math.abs(normalized - userZoom) < 0.001f) return@post
            userZoom = normalized
            refreshRepeatingRequest()
        }
    }

    fun setDisplayRotation(rotation: Int) {
        cameraHandler.post {
            if (displayRotation == rotation) return@post
            displayRotation = rotation
            if (active) {
                desiredLens?.let { openInternal(it) }
            }
        }
    }

    fun capture() {
        cameraHandler.post { captureInternal() }
    }

    fun shutdown() {
        cameraHandler.post {
            active = false
            closeInternal()
            cameraThread.quitSafely()
        }
    }

    private fun openInternal(lens: LensOption) {
        closeInternal()
        val currentGeneration = generation
        val target = previewTarget ?: return
        if (!active) return

        val chars = try {
            cameraManager.getCameraCharacteristics(lens.openCameraId)
        } catch (e: Exception) {
            listener.onCameraError("Не удалось прочитать параметры объектива.", e)
            return
        }
        characteristics = chars
        activeLens = lens
        desiredLens = lens
        usePhysicalRequest = lens.physicalCameraId != null
        physicalFallbackNotified = false
        fallbackZoom = 1f

        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        if (map == null) {
            listener.onCameraError("Камера не сообщила доступные разрешения.", null)
            return
        }

        val selectedPreviewSize = choosePreviewSize(map)
        val selectedJpegSize = chooseJpegSize(map)
        if (selectedPreviewSize == null || selectedJpegSize == null) {
            listener.onCameraError("Камера не поддерживает необходимые форматы.", null)
            return
        }
        try {
            target.setBufferSize(selectedPreviewSize.width, selectedPreviewSize.height)
        } catch (e: Exception) {
            Log.w(TAG, "setDefaultBufferSize failed", e)
        }

        val displayDegrees = displayRotationDegrees()
        val previewDimensions = PreviewDimensions(
            width = selectedPreviewSize.width,
            height = selectedPreviewSize.height,
            // Content orientation is used only for crop-to-fill aspect. The
            // actual sensor rotation and selfie mirror arrive through the
            // SurfaceTexture transform supplied by CameraService.
            contentRotationDegrees = jpegRotation(chars, lens),
            displayCorrectionDegrees = (360 - displayDegrees) % 360
        )

        val reader = try {
            ImageReader.newInstance(
                selectedJpegSize.width,
                selectedJpegSize.height,
                ImageFormat.JPEG,
                2
            )
        } catch (e: Exception) {
            listener.onCameraError("Не удалось подготовить захват полного разрешения.", e)
            return
        }
        imageReader = reader
        reader.setOnImageAvailableListener({ onImageAvailable(it) }, cameraHandler)

        try {
            cameraManager.openCamera(
                lens.openCameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        if (currentGeneration != generation || !active) {
                            device.close()
                            return
                        }
                        cameraDevice = device
                        createCaptureSession(
                            device = device,
                            target = target,
                            preview = previewDimensions,
                            jpegReader = reader
                        )
                    }

                    override fun onDisconnected(device: CameraDevice) {
                        device.close()
                        if (currentGeneration == generation) {
                            closeInternal()
                            listener.onCameraError("Камера отключена другим приложением.")
                        }
                    }

                    override fun onError(device: CameraDevice, error: Int) {
                        device.close()
                        if (currentGeneration == generation) {
                            closeInternal()
                            listener.onCameraError("Ошибка Camera2 (код $error).")
                        }
                    }
                },
                cameraHandler
            )
        } catch (e: CameraAccessException) {
            closeInternal()
            listener.onCameraError("Нет доступа к камере.", e)
        } catch (e: SecurityException) {
            closeInternal()
            listener.onCameraError("Разрешение на камеру отозвано.", e)
        } catch (e: Exception) {
            closeInternal()
            listener.onCameraError("Не удалось открыть камеру.", e)
        }
    }

    private fun createCaptureSession(
        device: CameraDevice,
        target: PreviewTarget,
        preview: PreviewDimensions,
        jpegReader: ImageReader
    ) {
        val physicalId = activeLens?.physicalCameraId
        if (physicalId != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // A physical output configuration is how Camera2 binds streams to a
            // real lens inside a logical multi-camera. This is the key difference
            // between true optical switching and a digital crop.
            try {
                createConfiguredSession(
                    device = device,
                    target = target,
                    preview = preview,
                    jpegReader = jpegReader,
                    physicalId = physicalId
                )
                return
            } catch (e: Exception) {
                Log.w(TAG, "Physical output configuration rejected", e)
                usePhysicalRequest = false
                fallbackZoom = activeLens?.zoomFactor ?: 1f
                physicalFallbackNotified = false
            }
        }
        createConfiguredSession(
            device = device,
            target = target,
            preview = preview,
            jpegReader = jpegReader,
            physicalId = null
        )
    }

    private fun createConfiguredSession(
        device: CameraDevice,
        target: PreviewTarget,
        preview: PreviewDimensions,
        jpegReader: ImageReader,
        physicalId: String?
    ) {
        val usePhysical = physicalId != null
        val sessionCallback = object : CameraCaptureSession.StateCallback() {
            override fun onConfigured(session: CameraCaptureSession) {
                if (!active || cameraDevice !== device) {
                    session.close()
                    return
                }
                usePhysicalRequest =
                    usePhysical && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                captureSession = session
                try {
                    val request = buildPreviewRequest(device, target.surface)
                    session.setRepeatingRequest(request, null, cameraHandler)
                    cameraReady = true
                    listener.onCameraConfigured(activeLens ?: return, preview)
                    notifyFallbackIfNeeded()
                } catch (e: Exception) {
                    closeInternal()
                    listener.onCameraError("Не удалось запустить превью.", e)
                }
            }

            override fun onConfigureFailed(session: CameraCaptureSession) {
                if (cameraDevice !== device || !active) return
                if (usePhysical && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    // Some OEMs advertise physical IDs but cannot create a
                    // session bound to them. Retry on the logical stream and use
                    // the best available digital approximation.
                    Log.w(TAG, "Physical session failed; retrying logical session")
                    usePhysicalRequest = false
                    fallbackZoom = activeLens?.zoomFactor ?: 1f
                    physicalFallbackNotified = false
                    createConfiguredSession(
                        device = device,
                        target = target,
                        preview = preview,
                        jpegReader = jpegReader,
                        physicalId = null
                    )
                } else {
                    closeInternal()
                    listener.onCameraError("Не удалось создать сессию камеры.")
                }
            }
        }

        try {
            if (usePhysical && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val outputs = listOf(
                    OutputConfiguration(target.surface).apply {
                        setPhysicalCameraId(physicalId)
                    },
                    OutputConfiguration(jpegReader.surface).apply {
                        setPhysicalCameraId(physicalId)
                    }
                )
                val executor = Executor { command -> cameraHandler.post(command) }
                device.createCaptureSession(
                    SessionConfiguration(
                        SessionConfiguration.SESSION_REGULAR,
                        outputs,
                        executor,
                        sessionCallback
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                device.createCaptureSession(
                    listOf(target.surface, jpegReader.surface),
                    sessionCallback,
                    cameraHandler
                )
            }
        } catch (e: Exception) {
            if (usePhysical && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                Log.w(TAG, "Physical session creation threw; retrying logical", e)
                usePhysicalRequest = false
                fallbackZoom = activeLens?.zoomFactor ?: 1f
                physicalFallbackNotified = false
                createConfiguredSession(
                    device = device,
                    target = target,
                    preview = preview,
                    jpegReader = jpegReader,
                    physicalId = null
                )
            } else {
                closeInternal()
                listener.onCameraError("Не удалось настроить сессию камеры.", e)
            }
        }
    }

    private fun buildPreviewRequest(
        device: CameraDevice,
        previewSurface: Surface
    ): CaptureRequest {
        val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
        builder.addTarget(previewSurface)
        builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
        builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
        setAfMode(builder)
        setBestFpsRange(builder)
        applyPreviewFlash(builder)
        applyLensSelection(builder)
        return builder.build()
    }

    /**
     * FLASH ON is represented as a real torch during preview, so the user gets
     * immediate visual feedback and the LED can be used for framing. AUTO keeps
     * the LED off until the shutter and lets the AE precapture/flash logic fire
     * it. OFF always forces the LED off.
     */
    private fun applyPreviewFlash(builder: CaptureRequest.Builder) {
        val hasFlash = characteristicsHasFlash()
        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
        if (hasFlash && flashMode == FlashMode.ON) {
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
        } else {
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
        }
    }

    private fun refreshRepeatingRequest() {
        val device = cameraDevice ?: return
        val session = captureSession ?: return
        val target = previewTarget ?: return
        if (!cameraReady) return
        try {
            session.setRepeatingRequest(
                buildPreviewRequest(device, target.surface),
                null,
                cameraHandler
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unable to refresh preview after flash change", e)
        }
    }

    private fun characteristicsHasFlash(): Boolean =
        characteristics?.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

    private fun captureInternal() {
        val session = captureSession
        val device = cameraDevice
        val reader = imageReader
        val lens = activeLens
        if (!cameraReady || session == null || device == null || reader == null || lens == null) {
            listener.onCaptureIssue("Камера ещё не готова.")
            return
        }
        if (capturePending) {
            listener.onCaptureIssue("Камера ещё занята предыдущим кадром.")
            return
        }
        capturePending = true
        cameraHandler.postDelayed(captureTimeout, CAPTURE_TIMEOUT_MS)

        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            builder.addTarget(reader.surface)
            builder.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            builder.set(CaptureRequest.JPEG_ORIENTATION, jpegRotation(characteristics, lens))
            builder.set(CaptureRequest.JPEG_QUALITY, (95).toByte())
            if (characteristics
                    ?.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
                    ?.contains(CaptureRequest.NOISE_REDUCTION_MODE_FAST) == true
            ) {
                builder.set(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_FAST
                )
            }
            setAfMode(builder)
            applyFlash(builder)
            applyLensSelection(builder)

            session.capture(
                builder.build(),
                object : CameraCaptureSession.CaptureCallback() {
                    override fun onCaptureStarted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        timestamp: Long,
                        frameNumber: Long
                    ) {
                        // The shutter animation is driven by the UI immediately.
                    }

                    override fun onCaptureFailed(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        failure: CaptureFailure
                    ) {
                        capturePending = false
                        cameraHandler.removeCallbacks(captureTimeout)
                        listener.onCaptureIssue("Затвор не сработал. Попробуйте ещё раз.")
                    }

                    override fun onCaptureCompleted(
                        session: CameraCaptureSession,
                        request: CaptureRequest,
                        result: TotalCaptureResult
                    ) {
                        // JPEG arrives through ImageReader.
                    }
                },
                cameraHandler
            )
        } catch (e: Exception) {
            capturePending = false
            cameraHandler.removeCallbacks(captureTimeout)
            listener.onCaptureIssue("Не удалось сделать снимок.")
        }
    }

    private fun onImageAvailable(reader: ImageReader) {
        val image = try {
            reader.acquireNextImage()
        } catch (e: Exception) {
            null
        } ?: return

        try {
            val buffer = image.planes.firstOrNull()?.buffer
            if (buffer == null) {
                capturePending = false
                cameraHandler.removeCallbacks(captureTimeout)
                listener.onCaptureIssue("Камера вернула пустой кадр.")
                return
            }
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            if (bytes.isEmpty()) {
                capturePending = false
                cameraHandler.removeCallbacks(captureTimeout)
                listener.onCaptureIssue("Камера вернула пустой JPEG.")
                return
            }
            capturePending = false
            cameraHandler.removeCallbacks(captureTimeout)
            activeLens?.let { lens ->
                listener.onJpegAvailable(
                    JpegFrame(
                        bytes = bytes,
                        lens = lens,
                        capturedAtMillis = System.currentTimeMillis()
                    )
                )
            }
        } catch (e: Exception) {
            capturePending = false
            cameraHandler.removeCallbacks(captureTimeout)
            listener.onCaptureIssue("Не удалось прочитать кадр.")
        } finally {
            image.close()
        }
    }

    private fun applyFlash(builder: CaptureRequest.Builder) {
        if (!characteristicsHasFlash()) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
            return
        }
        when (flashMode) {
            FlashMode.AUTO -> {
                // Let AE decide whether the strobe is required. Do not set
                // FLASH_MODE here: the AE mode owns auto-flash firing.
                builder.set(
                    CaptureRequest.CONTROL_AE_MODE,
                    CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH
                )
            }

            FlashMode.ON -> {
                // The LED is already on as a torch in the repeating preview
                // request. Keep it on for the still frame instead of issuing a
                // conflicting strobe request.
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
            }

            FlashMode.OFF -> {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
            }
        }
    }

    private fun setAfMode(builder: CaptureRequest.Builder) {
        val modes = characteristics?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: return
        when {
            modes.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) ->
                builder.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )

            modes.contains(CaptureRequest.CONTROL_AF_MODE_AUTO) ->
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_AUTO)

            else ->
                builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
        }
    }

    private fun setBestFpsRange(builder: CaptureRequest.Builder) {
        val ranges = characteristics
            ?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?: return
        val best = ranges
            .filter { it.upper >= 30 }
            .maxByOrNull { it.upper * 1000 + it.lower }
            ?: return
        builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, best)
    }

    private fun applyLensSelection(builder: CaptureRequest.Builder) {
        // User zoom (Polaroid framing) and the physical-module fallback can
        // overlap; crop only once using the strongest required ratio.
        val digitalZoom = maxOf(
            userZoom,
            if (!usePhysicalRequest) fallbackZoom else 1f
        )
        if (digitalZoom > 1.0001f) {
            applyDigitalZoom(builder, digitalZoom)
        }
    }

    private fun applyDigitalZoom(builder: CaptureRequest.Builder, requestedZoom: Float) {
        val chars = characteristics ?: return
        val zoom = requestedZoom.coerceAtLeast(1f)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val range = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
            if (range != null && zoom in range.lower..range.upper) {
                builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, zoom)
                return
            }
        }

        val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
        val cropWidth = (activeArray.width() / zoom).roundToInt().coerceAtLeast(1)
        val cropHeight = (activeArray.height() / zoom).roundToInt().coerceAtLeast(1)
        val left = (activeArray.width() - cropWidth) / 2
        val top = (activeArray.height() - cropHeight) / 2
        builder.set(
            CaptureRequest.SCALER_CROP_REGION,
            Rect(left, top, left + cropWidth, top + cropHeight)
        )
    }

    private fun notifyFallbackIfNeeded() {
        val lens = activeLens ?: return
        if (!usePhysicalRequest && lens.physicalCameraId != null && !physicalFallbackNotified) {
            physicalFallbackNotified = true
            val detail = if (lens.zoomFactor < 0.99f) {
                "Оптический модуль ${lens.zoomLabel} недоступен, используется основной объектив."
            } else {
                "Оптический модуль ${lens.zoomLabel} недоступен, включён цифровой зум."
            }
            listener.onLensFallback(detail)
        }
    }

    private fun choosePreviewSize(map: StreamConfigurationMap): Size? {
        val sizes = try {
            map.getOutputSizes(android.graphics.SurfaceTexture::class.java)?.toList()
        } catch (e: Exception) {
            null
        } ?: return null
        if (sizes.isEmpty()) return null

        val fourThree = sizes.filter {
            it.width <= 1920 && it.height <= 1440 &&
                abs(it.width.toFloat() / it.height - 4f / 3f) < 0.04f
        }
        return fourThree.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes.filter { it.width * it.height <= 1920 * 1080 }
                .minByOrNull { abs(it.width.toFloat() / it.height - 4f / 3f) }
            ?: sizes.minByOrNull { abs(it.width.toFloat() / it.height - 4f / 3f) }
    }

    private fun chooseJpegSize(map: StreamConfigurationMap): Size? {
        val sizes = try {
            map.getOutputSizes(ImageFormat.JPEG)?.toList()
        } catch (e: Exception) {
            null
        } ?: return null
        if (sizes.isEmpty()) return null

        // Prefer the largest 4:3 JPEG: it fills the viewfinder without a framing
        // surprise and is the native aspect for almost every phone sensor.
        val fourThree = sizes.filter {
            abs(it.width.toFloat() / it.height - 4f / 3f) < 0.025f
        }
        return fourThree.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes.maxByOrNull { it.width.toLong() * it.height }
    }

    private fun jpegRotation(chars: CameraCharacteristics?, lens: LensOption): Int {
        val sensor = chars?.get(CameraCharacteristics.SENSOR_ORIENTATION)
            ?: lens.sensorOrientation
        val displayDegrees = displayRotationDegrees()
        return if (lens.facing == LensFacing.FRONT) {
            (sensor + displayDegrees) % 360
        } else {
            (sensor - displayDegrees + 360) % 360
        }
    }

    private fun displayRotationDegrees(): Int = when (displayRotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

    private fun closeInternal() {
        generation++
        val lostCapture = capturePending
        cameraHandler.removeCallbacks(captureTimeout)
        cameraReady = false
        capturePending = false
        try {
            captureSession?.stopRepeating()
        } catch (_: Exception) {
        }
        try {
            captureSession?.abortCaptures()
        } catch (_: Exception) {
        }
        try {
            captureSession?.close()
        } catch (_: Exception) {
        }
        captureSession = null
        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null
        try {
            cameraDevice?.close()
        } catch (_: Exception) {
        }
        cameraDevice = null
        activeLens = null
        characteristics = null
        usePhysicalRequest = false
        fallbackZoom = 1f
        if (lostCapture) {
            listener.onCaptureCancelled()
        }
    }

    companion object {
        private const val TAG = "Camera2Controller"
        private const val CAPTURE_TIMEOUT_MS = 15_000L
    }
}
