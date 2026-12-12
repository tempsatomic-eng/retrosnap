package com.retrosnap.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.util.Log
import android.view.Surface
import android.view.TextureView
import com.retrosnap.R
import com.retrosnap.model.FilterSettings
import com.retrosnap.model.LargeFormatMath
import kotlin.math.roundToInt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * TextureView-backed GL preview.
 *
 * Camera2 renders into a private external-OES SurfaceTexture. A dedicated EGL
 * thread applies the film shader and blits the result into the TextureView's own
 * SurfaceTexture. This keeps the full Camera2 pipeline on the GPU and avoids
 * CPU pixel copies at 30/60 fps.
 */
class GlesCameraPreview @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : TextureView(context, attrs), TextureView.SurfaceTextureListener,
    SurfaceTexture.OnFrameAvailableListener {

    interface SurfaceListener {
        fun onCameraSurfaceReady(surface: Surface, setBufferSize: (Int, Int) -> Unit)
        fun onCameraSurfaceReleased()
        fun onRendererError(message: String)
        fun onPreviewSnapshot(bitmap: Bitmap)
        fun onFilterAtlas(frame: FilterAtlasFrame)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var renderThread: HandlerThread? = null
    private var renderHandler: Handler? = null

    @Volatile
    private var shutdownInProgress = false
    private var pendingSurface: SurfaceTexture? = null
    private var pendingSurfaceWidth = 0
    private var pendingSurfaceHeight = 0

    @Volatile
    private var filter = FilterSettings()

    @Volatile
    private var contentRotationDegrees = 0

    @Volatile
    private var displayCorrectionDegrees = 0

    @Volatile
    private var framingRect: Rect? = null

    @Volatile
    private var shotSeed = 0

    @Volatile
    private var shakeX = 0f

    @Volatile
    private var shakeY = 0f

    @Volatile
    private var cameraBufferWidth = 0

    @Volatile
    private var cameraBufferHeight = 0

    @Volatile
    private var pendingBufferWidth = 0

    @Volatile
    private var pendingBufferHeight = 0

    @Volatile
    private var surfaceListener: SurfaceListener? = null

    @Volatile
    private var cameraSurface: Surface? = null

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglWindowSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null
    private var windowSurface: Surface? = null

    private var program = 0
    private var vertexBuffer: FloatBuffer? = null
    private var oesTextureId = 0
    private var noiseTextureId = 0
    private val noiseTextureSize = 256
    private var cameraSurfaceTexture: SurfaceTexture? = null
    private var snapshotFbo = 0
    private var snapshotTextureId = 0
    @Volatile
    private var snapshotWidth = 256
    @Volatile
    private var snapshotHeight = 256
    private var snapshotFboWidth = 0
    private var snapshotFboHeight = 0
    private var framesSinceSnapshot = 0
    private var lastSnapshotAt = 0L

    @Volatile
    private var snapshotPending = true

    @Volatile
    private var snapshotWaiter: ((Bitmap?) -> Unit)? = null

    @Volatile
    private var atlasSpecs: List<FilterSettings> = emptyList()
    @Volatile
    private var atlasIds: List<String> = emptyList()
    @Volatile
    private var atlasRevision = 0
    private var atlasRenderedRevision = -1
    private var lastAtlasAt = 0L

    private var atlasFbo = 0
    private var atlasTextureId = 0
    private val atlasCell = 128
    private val atlasColumns = 1
    private val atlasRows = 1

    private val uniformLocations = HashMap<String, Int>(24)
    private var positionLocation = -1
    private var texCoordLocation = -1
    private var textureUniform = -1
    private var textureMatrixUniform = -1

    private val textureMatrix = FloatArray(16).also {
        android.opengl.Matrix.setIdentityM(it, 0)
    }

    @Volatile
    private var viewWidth = 1

    @Volatile
    private var viewHeight = 1

    private var initialized = false

    init {
        surfaceTextureListener = this
    }

    fun setFilterSettings(settings: FilterSettings) {
        filter = settings
        requestRender()
    }

    fun setShotSeed(seed: Int) {
        if (shotSeed == seed) return
        shotSeed = seed
        requestRender()
    }

    /**
     * Supplies the current filter family to the GPU atlas. The active filter
     * must already include render modifiers (LEAK/PAPER) in its settings.
     */
    fun setFilterAtlasSpecs(
        specs: List<FilterSettings>,
        ids: List<String>
    ) {
        if (atlasSpecs == specs && atlasIds == ids) return
        atlasSpecs = specs
        atlasIds = ids
        atlasRevision++
        atlasRenderedRevision = -1
        lastAtlasAt = 0L
        requestRender()
    }

    /** Shake is in TextureView pixels; it never touches layout/bounds. */
    /**
     * Ask the render thread for a fresh filter-card snapshot. The 3 s
     * background cadence is too slow for a shutter: a lens/facing change or a
     * pan could otherwise animate an old scene.
     */
    fun requestSnapshot() {
        val handler = renderHandler ?: return
        handler.post {
            snapshotPending = true
            drawFrame()
        }
    }

    /**
     * Capture the current preview synchronously (bounded wait) so a flight card
     * uses the frame the user just saw instead of a snapshot up to 3 s old.
     * Must be called off the GL render thread; 120 ms is enough for 1-3 frames.
     */
    fun snapshotNow(timeoutMs: Long = 120L): Bitmap? {
        val handler = renderHandler ?: return null
        val latch = CountDownLatch(1)
        val result = AtomicReference<Bitmap?>(null)
        snapshotWaiter = { bitmap ->
            result.set(bitmap)
            latch.countDown()
        }
        handler.post {
            snapshotPending = true
            drawFrame()
        }
        return if (latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            result.get()
        } else {
            snapshotWaiter = null
            null
        }
    }

    fun setShake(dx: Float, dy: Float) {
        if (shakeX == dx && shakeY == dy) return
        shakeX = dx
        shakeY = dy
        requestRender()
    }

    /**
     * Makes the filter-card snapshot match the visible plate aspect instead of
     * always being a square. Reallocates the FBO on the render thread.
     */
    fun setSnapshotAspect(aspect: Float) {
        val height = 256
        val width = (height * aspect.coerceIn(0.5f, 2f)).roundToInt()
            .coerceIn(128, 512)
        if (width == snapshotWidth && height == snapshotHeight) return
        snapshotWidth = width
        snapshotHeight = height
        snapshotPending = true
        val handler = renderHandler
        if (handler != null) {
            handler.post {
                if (initialized) createSnapshotTarget()
            }
        }
        requestRender()
    }

    /**
     * Restricts the camera preview to an exact window in TextureView pixels.
     * Used by the old-Polaroid mode so the visible crop matches the saved card.
     * Coordinates are top-left based, like Compose's boundsInRoot().
     */
    fun setFramingRect(rect: Rect?) {
        val normalized = rect?.takeIf { it.width() > 0 && it.height() > 0 }
        if (normalized == framingRect) return
        framingRect = normalized
        requestRender()
    }

    fun setPreviewTransform(contentRotationDegrees: Int, displayCorrectionDegrees: Int) {
        val newContent = ((contentRotationDegrees % 360) + 360) % 360
        val newDisplay = ((displayCorrectionDegrees % 360) + 360) % 360
        val changed = this.contentRotationDegrees != newContent ||
            this.displayCorrectionDegrees != newDisplay
        this.contentRotationDegrees = newContent
        this.displayCorrectionDegrees = newDisplay
        if (changed) {
            snapshotPending = true
            framesSinceSnapshot = 0
        }
        requestRender()
    }

    fun setSurfaceListener(listener: SurfaceListener?) {
        surfaceListener = listener
        val readySurface = cameraSurface
        if (listener != null && readySurface != null && readySurface.isValid) {
            mainHandler.post {
                if (cameraSurface === readySurface) {
                    listener.onCameraSurfaceReady(readySurface, ::setCameraBufferSize)
                }
            }
        }
    }

    private fun setCameraBufferSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        pendingBufferWidth = width
        pendingBufferHeight = height
        val handler = renderHandler
        if (handler == null) return
        handler.post {
            cameraBufferWidth = width
            cameraBufferHeight = height
            try {
                cameraSurfaceTexture?.setDefaultBufferSize(width, height)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to resize camera SurfaceTexture", e)
            }
            snapshotPending = true
            framesSinceSnapshot = 0
            drawFrame()
        }
    }

    private fun requestRender() {
        renderHandler?.post { drawFrame() }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        if (renderThread != null) return
        if (shutdownInProgress) {
            pendingSurface?.release()
            pendingSurface = surface
            pendingSurfaceWidth = viewWidth
            pendingSurfaceHeight = viewHeight
            return
        }
        startRenderer(surface, viewWidth, viewHeight)
    }

    private fun startRenderer(surface: SurfaceTexture, width: Int, height: Int) {
        if (renderThread != null) return
        val thread = HandlerThread("RetroSnap-GL")
        thread.start()
        renderThread = thread
        renderHandler = Handler(thread.looper)
        renderHandler?.post {
            initialize(surface, width.coerceAtLeast(1), height.coerceAtLeast(1))
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        if (shutdownInProgress) return
        renderHandler?.post {
            try {
                surface.setDefaultBufferSize(viewWidth, viewHeight)
            } catch (_: Exception) {
            }
            drawFrame()
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        surfaceListener?.onCameraSurfaceReleased()
        val thread = renderThread
        val handler = renderHandler
        if (thread == null || handler == null || shutdownInProgress) {
            pendingSurface?.release()
            pendingSurface = null
            surface.release()
            return false
        }

        // Do not block the main thread while the GL thread is torn down.
        // We take ownership of the SurfaceTexture (return false) and release
        // it only after EGL/FBO cleanup has finished.
        shutdownInProgress = true
        renderThread = null
        renderHandler = null
        cameraSurface = null
        initialized = false
        val posted = handler.post {
            try {
                releaseGl()
            } finally {
                try {
                    surface.release()
                } catch (_: Exception) {
                }
                thread.quitSafely()
                mainHandler.post {
                    shutdownInProgress = false
                    val next = pendingSurface
                    pendingSurface = null
                    if (next != null) {
                        startRenderer(
                            next,
                            pendingSurfaceWidth.coerceAtLeast(1),
                            pendingSurfaceHeight.coerceAtLeast(1)
                        )
                    }
                }
            }
        }
        if (!posted) {
            shutdownInProgress = false
            surface.release()
            return false
        }
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    override fun onFrameAvailable(surfaceTexture: SurfaceTexture?) {
        if (!initialized) return
        try {
            cameraSurfaceTexture?.updateTexImage()
            cameraSurfaceTexture?.getTransformMatrix(textureMatrix)
        } catch (e: Exception) {
            Log.w(TAG, "updateTexImage failed", e)
            return
        }

        framesSinceSnapshot++
        val now = SystemClock.elapsedRealtime()
        val shouldSnap = cameraBufferWidth > 0 &&
            snapshotFbo != 0 &&
            framesSinceSnapshot >= 2 &&
            (snapshotPending || now - lastSnapshotAt >= SNAPSHOT_INTERVAL_MS)
        if (shouldSnap) {
            captureSnapshot()
        }
        drawFrame()
    }

    private fun initialize(textureViewTexture: SurfaceTexture, width: Int, height: Int) {
        try {
            textureViewTexture.setDefaultBufferSize(width, height)
            windowSurface = Surface(textureViewTexture)

            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) error("No EGL display")
            eglDisplay = display
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                error("eglInitialize failed")
            }

            val attribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 0,
                EGL14.EGL_STENCIL_SIZE, 0,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val configCount = IntArray(1)
            if (!EGL14.eglChooseConfig(
                    display, attribs, 0, configs, 0, 1, configCount, 0
                ) || configCount[0] == 0
            ) {
                error("No EGL config")
            }
            eglConfig = configs[0]

            val context = EGL14.eglCreateContext(
                display,
                eglConfig,
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                    EGL14.EGL_NONE
                ),
                0
            )
            if (context == EGL14.EGL_NO_CONTEXT) error("eglCreateContext failed")
            eglContext = context

            val surface = EGL14.eglCreateWindowSurface(
                display,
                eglConfig,
                windowSurface,
                intArrayOf(EGL14.EGL_NONE),
                0
            )
            if (surface == EGL14.EGL_NO_SURFACE) error("eglCreateWindowSurface failed")
            eglWindowSurface = surface

            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                error("eglMakeCurrent failed")
            }
            EGL14.eglSwapInterval(display, 1)

            program = createProgram(FilterShader.PREVIEW_VERTEX, FilterShader.PREVIEW_FRAGMENT)
            vertexBuffer = createVertexBuffer()
            positionLocation = GLES20.glGetAttribLocation(program, "aPosition")
            texCoordLocation = GLES20.glGetAttribLocation(program, "aTexCoord")
            textureUniform = GLES20.glGetUniformLocation(program, "uTexture")
            textureMatrixUniform = GLES20.glGetUniformLocation(program, "uTexMatrix")

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            oesTextureId = textures[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE
            )
            GLES20.glTexParameteri(
                GLES11Ext.GL_TEXTURE_EXTERNAL_OES,
                GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE
            )
            createNoiseTexture()
            createSnapshotTarget()

            val cameraTexture = SurfaceTexture(oesTextureId)
            cameraTexture.setDefaultBufferSize(
                if (pendingBufferWidth > 0) pendingBufferWidth else 1280,
                if (pendingBufferHeight > 0) pendingBufferHeight else 960
            )
            cameraTexture.setOnFrameAvailableListener(this, renderHandler)
            cameraSurfaceTexture = cameraTexture
            val surfaceForCamera = Surface(cameraTexture)
            cameraSurface = surfaceForCamera
            if (pendingBufferWidth > 0 && pendingBufferHeight > 0) {
                cameraBufferWidth = pendingBufferWidth
                cameraBufferHeight = pendingBufferHeight
            }

            initialized = true
            viewWidth = width
            viewHeight = height
            snapshotPending = true
            framesSinceSnapshot = 0
            drawFrame()

            mainHandler.post {
                surfaceListener?.onCameraSurfaceReady(
                    surfaceForCamera,
                    ::setCameraBufferSize
                )
            }
        } catch (e: Throwable) {
            Log.e(TAG, "GL preview initialization failed", e)
            releaseGl()
            mainHandler.post {
                surfaceListener?.onRendererError(
                    "Не удалось запустить GPU-превью. Проверьте поддержку OpenGL ES 2.0."
                )
            }
        }
    }

    private fun drawFrame() {
        if (!initialized || viewWidth <= 0 || viewHeight <= 0) return
        val display = eglDisplay
        val surface = eglWindowSurface
        if (display == EGL14.EGL_NO_DISPLAY || surface == EGL14.EGL_NO_SURFACE) return

        try {
            EGL14.eglMakeCurrent(display, surface, surface, eglContext)
            GLES20.glViewport(0, 0, viewWidth, viewHeight)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            if (cameraBufferWidth <= 0 || cameraBufferHeight <= 0) {
                EGL14.eglSwapBuffers(display, surface)
                return
            }

            val viewport = effectiveViewport()
            GLES20.glViewport(
                viewport.left,
                viewport.top,
                viewport.width(),
                viewport.height()
            )
            GLES20.glUseProgram(program)
            val scale = coverScaleFor(
                viewport.width().toFloat() / viewport.height().toFloat()
            )
            val time = ((SystemClock.elapsedRealtime() % 100_000L) / 1000f)

            setUniform2f("uScale", scale.first, scale.second)
            setUniform2f(
                "uResolution",
                viewport.width().toFloat(),
                viewport.height().toFloat()
            )
            setUniform2f(
                "uViewportOrigin",
                viewport.left.toFloat(),
                viewport.top.toFloat()
            )
            setUniform1f("uRotation", displayCorrectionDegrees.toFloat())
            // Sensor rotation + selfie mirror are already part of uTexMatrix.
            setUniform1f("uMirror", 0f)
            setUniform1f("uTime", time)
            setUniform2f(
                "uShake",
                shakeX / viewWidth.toFloat(),
                shakeY / viewHeight.toFloat()
            )
            applyFilterUniforms(
                settings = filter,
                seed = shotSeed,
                contentAspect = contentAspect(),
                viewAspect = viewport.width().toFloat() /
                    viewport.height().toFloat(),
                pixelHeight = viewport.height().toFloat()
            )

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glUniform1i(textureUniform, 0)
            bindNoiseTexture()
            GLES20.glUniformMatrix4fv(
                textureMatrixUniform,
                1,
                false,
                textureMatrix,
                0
            )

            drawQuad()
            renderAtlasIfDue()
            EGL14.eglSwapBuffers(display, surface)
        } catch (e: Exception) {
            Log.w(TAG, "Preview draw failed", e)
        }
    }

    /**
     * The camera buffer is always landscape; after CameraService's SurfaceTexture
     * transform the content can be portrait. Scale the quad just enough to cover
     * the viewport without distortion (center crop).
     */
    private fun effectiveViewport(): Rect {
        val rect = framingRect
        if (rect == null) return Rect(0, 0, viewWidth, viewHeight)
        val left = rect.left.coerceIn(0, (viewWidth - 1).coerceAtLeast(0))
        val top = rect.top.coerceIn(0, (viewHeight - 1).coerceAtLeast(0))
        val right = rect.right.coerceIn(left + 1, viewWidth)
        val bottom = rect.bottom.coerceIn(top + 1, viewHeight)
        // glViewport uses a bottom-left origin.
        return Rect(left, viewHeight - bottom, right, viewHeight - top)
    }

    private fun coverScaleFor(viewAspect: Float): Pair<Float, Float> {
        val rotated = contentRotationDegrees % 180 != 0
        val contentAspect = if (rotated) {
            cameraBufferHeight.toFloat() / cameraBufferWidth.toFloat()
        } else {
            cameraBufferWidth.toFloat() / cameraBufferHeight.toFloat()
        }
        return if (viewAspect < contentAspect) {
            (contentAspect / viewAspect).coerceAtMost(6f) to 1f
        } else {
            1f to (viewAspect / contentAspect).coerceAtMost(6f)
        }
    }

    private fun drawQuad() {
        val buffer = vertexBuffer ?: return
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(positionLocation)
        GLES20.glVertexAttribPointer(
            positionLocation, 2, GLES20.GL_FLOAT, false, STRIDE, buffer
        )
        buffer.position(2)
        GLES20.glEnableVertexAttribArray(texCoordLocation)
        GLES20.glVertexAttribPointer(
            texCoordLocation, 2, GLES20.GL_FLOAT, false, STRIDE, buffer
        )
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(positionLocation)
        GLES20.glDisableVertexAttribArray(texCoordLocation)
    }

    private fun releaseSnapshotTarget() {
        if (snapshotFbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(snapshotFbo), 0)
            snapshotFbo = 0
        }
        if (snapshotTextureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(snapshotTextureId), 0)
            snapshotTextureId = 0
        }
        snapshotFboWidth = 0
        snapshotFboHeight = 0
    }

    private fun createNoiseTexture() {
        if (noiseTextureId != 0) return
        val bitmap = try {
            BitmapFactory.decodeResource(context.resources, R.drawable.filter_blue_noise)
        } catch (_: Exception) {
            null
        } ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.rgb(128, 128, 128))
        }
        try {
            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            noiseTextureId = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noiseTextureId)
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D,
                GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_NEAREST
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D,
                GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_NEAREST
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D,
                GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_REPEAT
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D,
                GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_REPEAT
            )
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        } catch (e: Exception) {
            Log.w(TAG, "Noise texture upload failed", e)
            noiseTextureId = 0
        } finally {
            bitmap.recycle()
        }
    }

    private fun bindNoiseTexture() {
        if (noiseTextureId == 0) return
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noiseTextureId)
        GLES20.glUniform1i(location("uNoiseTexture"), 1)
        setUniform1f("uNoiseSize", noiseTextureSize.toFloat())
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    private fun createSnapshotTarget() {
        try {
            releaseSnapshotTarget()
            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            snapshotTextureId = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, snapshotTextureId)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_RGBA,
                snapshotWidth,
                snapshotHeight,
                0,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                null
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D,
                GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D,
                GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D,
                GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE
            )
            GLES20.glTexParameteri(
                GLES20.GL_TEXTURE_2D,
                GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE
            )

            val fbos = IntArray(1)
            GLES20.glGenFramebuffers(1, fbos, 0)
            snapshotFbo = fbos[0]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, snapshotFbo)
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER,
                GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D,
                snapshotTextureId,
                0
            )
            val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            snapshotFboWidth = snapshotWidth
            snapshotFboHeight = snapshotHeight
            if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                Log.w(TAG, "Snapshot FBO incomplete: $status")
                if (snapshotFbo != 0) {
                    GLES20.glDeleteFramebuffers(1, intArrayOf(snapshotFbo), 0)
                    snapshotFbo = 0
                }
                if (snapshotTextureId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(snapshotTextureId), 0)
                    snapshotTextureId = 0
                }
                snapshotFboWidth = 0
                snapshotFboHeight = 0
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to create snapshot target", e)
            snapshotFbo = 0
        }
    }

    private fun captureSnapshot() {
        if (snapshotFbo == 0 || cameraBufferWidth <= 0 || cameraBufferHeight <= 0) return
        val width = snapshotFboWidth
        val height = snapshotFboHeight
        if (width <= 0 || height <= 0) return
        snapshotPending = false
        framesSinceSnapshot = 0
        lastSnapshotAt = SystemClock.elapsedRealtime()
        try {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, snapshotFbo)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)

            val scale = coverScaleFor(width.toFloat() / height.toFloat())
            setUniform2f("uScale", scale.first, scale.second)
            setUniform2f(
                "uResolution",
                width.toFloat(),
                height.toFloat()
            )
            setUniform1f("uRotation", displayCorrectionDegrees.toFloat())
            setUniform2f("uViewportOrigin", 0f, 0f)
            setUniform1f("uMirror", 0f)
            setUniform1f("uTime", 0f)
            setUniform2f("uShake", 0f, 0f)
            applyNeutralFilterUniforms(
                contentAspect = contentAspect(),
                viewAspect = width.toFloat() / height.toFloat(),
                pixelHeight = height.toFloat()
            )

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glUniform1i(textureUniform, 0)
            bindNoiseTexture()
            GLES20.glUniformMatrix4fv(
                textureMatrixUniform,
                1,
                false,
                textureMatrix,
                0
            )
            drawQuad()

            val pixelCount = width * height
            val buffer = ByteBuffer
                .allocateDirect(pixelCount * 4)
                .order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(
                0,
                0,
                width,
                height,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                buffer
            )
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

            val pixels = IntArray(pixelCount)
            for (row in 0 until height) {
                val sourceRow = height - 1 - row
                var outIndex = row * width
                var sourceIndex = sourceRow * width * 4
                for (col in 0 until width) {
                    val r = buffer.get(sourceIndex).toInt() and 0xFF
                    val g = buffer.get(sourceIndex + 1).toInt() and 0xFF
                    val b = buffer.get(sourceIndex + 2).toInt() and 0xFF
                    pixels[outIndex] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    outIndex++
                    sourceIndex += 4
                }
            }
            val bitmap = Bitmap.createBitmap(
                width,
                height,
                Bitmap.Config.ARGB_8888
            )
            bitmap.setPixels(
                pixels,
                0,
                width,
                0,
                0,
                width,
                height
            )
            val waiter = snapshotWaiter
            snapshotWaiter = null
            waiter?.invoke(bitmap)
            mainHandler.post { surfaceListener?.onPreviewSnapshot(bitmap) }
        } catch (e: Exception) {
            Log.w(TAG, "Preview snapshot failed", e)
            try {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            } catch (_: Exception) {
            }
        }
    }

    private fun applyNeutralFilterUniforms(
        contentAspect: Float,
        viewAspect: Float,
        pixelHeight: Float
    ) {
        setUniform1f("uExposure", 0f)
        setUniform1f("uContrast", 1f)
        setUniform1f("uSaturation", 1f)
        setUniform1f("uWarmth", 0f)
        setUniform1f("uTint", 0f)
        setUniform1f("uFade", 0f)
        setUniform1f("uVignette", 0f)
        setUniform1f("uGrain", 0f)
        setUniform1f("uSoftFocus", 0f)
        setUniform1f("uSepia", 0f)
        setUniform3f("uShadowColor", 1f, 1f, 1f)
        setUniform1f("uShadowStrength", 0f)
        setUniform1f("uHighlightWarmth", 0f)
        setUniform1f("uHalation", 0f)
        setUniform1f("uAberration", 0f)
        setUniform1f("uFlash", 0f)
        setUniform4f("uPlateA", 0f, 0f, 0f, 0f)
        setUniform4f("uPlateB", 0f, 0f, 0f, 0f)
        setUniform4f("uPlateC", 0f, 0f, 0f, 0f)
        setUniform4f("uTlrA", 0f, 0f, 0f, 0f)
        setUniform4f(
            "uPlateParams",
            0f,
            contentAspect.coerceAtLeast(0.1f),
            viewAspect.coerceAtLeast(0.1f),
            1f / pixelHeight.coerceAtLeast(1f)
        )
        setUniform2f("uSeed", 0f, 0f)
    }

    private fun applyFilterUniforms(
        settings: FilterSettings,
        seed: Int,
        contentAspect: Float,
        viewAspect: Float,
        pixelHeight: Float
    ) {
        setUniform1f("uExposure", settings.exposure)
        setUniform1f("uContrast", settings.contrast)
        setUniform1f("uSaturation", settings.saturation)
        setUniform1f("uWarmth", settings.warmth)
        setUniform1f("uTint", settings.tint)
        setUniform1f("uFade", settings.fade)
        setUniform1f("uVignette", settings.vignette)
        setUniform1f("uGrain", settings.grain)
        setUniform1f("uSoftFocus", settings.softFocus)
        setUniform1f("uSepia", settings.sepia)
        setUniform3f("uShadowColor", settings.shadowR, settings.shadowG, settings.shadowB)
        setUniform1f("uShadowStrength", settings.shadowStrength)
        setUniform1f("uHighlightWarmth", settings.highlightWarmth)
        setUniform1f("uHalation", settings.halation)
        setUniform1f("uAberration", settings.aberration)
        setUniform1f("uFlash", settings.flash)
        setUniform4f(
            "uPlateA",
            settings.plateTexture,
            settings.plateStains,
            settings.plateScratches,
            settings.plateDust
        )
        setUniform4f(
            "uPlateB",
            settings.silverStarvation,
            settings.metallicSheen,
            settings.fieldSoftness,
            settings.orthoMix
        )
        setUniform4f(
            "uPlateC",
            settings.distortion,
            settings.monochrome,
            settings.plateCreases,
            settings.plateScuffs
        )
        setUniform4f(
            "uTlrA",
            settings.lightLeak,
            settings.crossProcess,
            settings.cyanotype,
            settings.autochrome
        )
        setUniform4f(
            "uPlateParams",
            if (LargeFormatMath.requiresEnhanced(settings)) 1f else 0f,
            contentAspect.coerceAtLeast(0.1f),
            viewAspect.coerceAtLeast(0.1f),
            1f / pixelHeight.coerceAtLeast(1f)
        )
        setUniform2f(
            "uSeed",
            LargeFormatMath.seedX(seed),
            LargeFormatMath.seedY(seed)
        )
    }

    private fun renderAtlasIfDue() {
        val specs = atlasSpecs
        if (specs.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        if (atlasRenderedRevision == atlasRevision &&
            now - lastAtlasAt < ATLAS_INTERVAL_MS
        ) {
            return
        }
        try {
            ensureAtlasTarget()
            val width = atlasColumns * atlasCell
            val height = atlasRows * atlasCell
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, atlasFbo)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)

            val cellAspect = 1f
            val scale = coverScaleFor(cellAspect)
            val cellAspectContent = contentAspect()
            specs.take(atlasColumns * atlasRows).forEachIndexed { index, settings ->
                val col = index % atlasColumns
                val row = index / atlasColumns
                // GL origin is bottom-left; render rows reversed so the
                // readback-flipped bitmap has row 0 at the top.
                val glRow = atlasRows - 1 - row
                GLES20.glViewport(
                    col * atlasCell,
                    glRow * atlasCell,
                    atlasCell,
                    atlasCell
                )
                setUniform2f("uScale", scale.first, scale.second)
                setUniform2f(
                    "uResolution",
                    atlasCell.toFloat(),
                    atlasCell.toFloat()
                )
                setUniform2f("uViewportOrigin", 0f, 0f)
                setUniform1f("uRotation", displayCorrectionDegrees.toFloat())
                setUniform1f("uMirror", 0f)
                setUniform1f("uTime", 0f)
                setUniform2f("uShake", 0f, 0f)
                applyFilterUniforms(
                    settings = settings,
                    seed = shotSeed,
                    contentAspect = cellAspectContent,
                    viewAspect = cellAspect,
                    pixelHeight = atlasCell.toFloat()
                )
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
                GLES20.glUniform1i(textureUniform, 0)
                bindNoiseTexture()
                GLES20.glUniformMatrix4fv(
                    textureMatrixUniform,
                    1,
                    false,
                    textureMatrix,
                    0
                )
                drawQuad()
            }

            val readW = width
            val readH = height
            val pixelCount = readW * readH
            val buffer = ByteBuffer
                .allocateDirect(pixelCount * 4)
                .order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(
                0,
                0,
                readW,
                readH,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                buffer
            )
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            val pixels = IntArray(pixelCount)
            for (r in 0 until readH) {
                val sourceRow = readH - 1 - r
                var out = r * readW
                var src = sourceRow * readW * 4
                for (c in 0 until readW) {
                    val red = buffer.get(src).toInt() and 0xFF
                    val green = buffer.get(src + 1).toInt() and 0xFF
                    val blue = buffer.get(src + 2).toInt() and 0xFF
                    pixels[out] = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
                    out++
                    src += 4
                }
            }
            val bitmap = Bitmap.createBitmap(
                readW,
                readH,
                Bitmap.Config.ARGB_8888
            )
            bitmap.setPixels(pixels, 0, readW, 0, 0, readW, readH)
            val ids = atlasIds.take(specs.size)
            val frame = FilterAtlasFrame(
                bitmap = bitmap,
                cellSize = atlasCell,
                columns = atlasColumns,
                rows = atlasRows,
                ids = ids
            )
            atlasRenderedRevision = atlasRevision
            lastAtlasAt = now
            mainHandler.post { surfaceListener?.onFilterAtlas(frame) }
        } catch (e: Exception) {
            Log.w(TAG, "Filter atlas render failed", e)
            try {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            } catch (_: Exception) {
            }
        }
    }

    private fun ensureAtlasTarget() {
        if (atlasFbo != 0 && atlasTextureId != 0) return
        val width = atlasColumns * atlasCell
        val height = atlasRows * atlasCell
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        atlasTextureId = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTextureId)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            width,
            height,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_MIN_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_MAG_FILTER,
            GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_WRAP_S,
            GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES20.GL_TEXTURE_2D,
            GLES20.GL_TEXTURE_WRAP_T,
            GLES20.GL_CLAMP_TO_EDGE
        )
        val fbos = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        atlasFbo = fbos[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, atlasFbo)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D,
            atlasTextureId,
            0
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            releaseAtlasTarget()
            throw IllegalStateException("Atlas framebuffer incomplete: $status")
        }
    }

    private fun releaseAtlasTarget() {
        if (atlasFbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(atlasFbo), 0)
            atlasFbo = 0
        }
        if (atlasTextureId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(atlasTextureId), 0)
            atlasTextureId = 0
        }
    }

    private fun contentAspect(): Float {
        val rotated = contentRotationDegrees % 180 != 0
        return if (rotated) {
            cameraBufferHeight.toFloat() / cameraBufferWidth.coerceAtLeast(1)
        } else {
            cameraBufferWidth.toFloat() / cameraBufferHeight.coerceAtLeast(1)
        }
    }

    private fun setUniform4f(name: String, a: Float, b: Float, c: Float, d: Float) {
        GLES20.glUniform4f(location(name), a, b, c, d)
    }

    private fun location(name: String): Int =
        uniformLocations.getOrPut(name) { GLES20.glGetUniformLocation(program, name) }

    private fun setUniform1f(name: String, value: Float) {
        GLES20.glUniform1f(location(name), value)
    }

    private fun setUniform2f(name: String, x: Float, y: Float) {
        GLES20.glUniform2f(location(name), x, y)
    }

    private fun setUniform3f(name: String, x: Float, y: Float, z: Float) {
        GLES20.glUniform3f(location(name), x, y, z)
    }

    private fun createVertexBuffer(): FloatBuffer {
        val vertices = floatArrayOf(
            -1f, -1f, 0f, 0f,
            1f, -1f, 1f, 0f,
            -1f, 1f, 0f, 1f,
            1f, 1f, 1f, 1f
        )
        val buffer = ByteBuffer
            .allocateDirect(vertices.size * FLOAT_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
        buffer.put(vertices).position(0)
        return buffer
    }

    private fun releaseGl() {
        try {
            val display = eglDisplay
            val window = eglWindowSurface
            if (display != EGL14.EGL_NO_DISPLAY &&
                window != EGL14.EGL_NO_SURFACE &&
                eglContext != EGL14.EGL_NO_CONTEXT
            ) {
                EGL14.eglMakeCurrent(display, window, window, eglContext)
            }

            try {
                cameraSurfaceTexture?.setOnFrameAvailableListener(null)
                cameraSurfaceTexture?.release()
            } catch (_: Exception) {
            }
            cameraSurfaceTexture = null
            cameraSurface?.release()
            cameraSurface = null

            if (program != 0) {
                GLES20.glDeleteProgram(program)
                program = 0
            }
            if (oesTextureId != 0) {
                val textures = intArrayOf(oesTextureId)
                GLES20.glDeleteTextures(1, textures, 0)
                oesTextureId = 0
            }
            if (noiseTextureId != 0) {
                val textures = intArrayOf(noiseTextureId)
                GLES20.glDeleteTextures(1, textures, 0)
                noiseTextureId = 0
            }
            releaseSnapshotTarget()
            releaseAtlasTarget()
            uniformLocations.clear()

            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    display,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_SURFACE,
                    EGL14.EGL_NO_CONTEXT
                )
                if (window != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(display, window)
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(display, eglContext)
                }
                EGL14.eglTerminate(display)
            }
            eglWindowSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
            eglDisplay = EGL14.EGL_NO_DISPLAY
            windowSurface?.release()
            windowSurface = null
        } catch (e: Exception) {
            Log.w(TAG, "GL cleanup failed", e)
        } finally {
            initialized = false
        }
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        if (program == 0) error("glCreateProgram failed")
        GLES20.glAttachShader(program, vertex)
        GLES20.glAttachShader(program, fragment)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            GLES20.glDeleteShader(vertex)
            GLES20.glDeleteShader(fragment)
            error("Program link failed: $log")
        }
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        return program
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) error("glCreateShader failed")
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            error("Shader compile failed: $log")
        }
        return shader
    }

    companion object {
        private const val TAG = "GlesCameraPreview"
        private const val EGL_OPENGL_ES2_BIT = 4
        private const val FLOAT_BYTES = 4
        private const val STRIDE = 4 * FLOAT_BYTES
        private const val SNAPSHOT_INTERVAL_MS = 3_000L
        private const val ATLAS_INTERVAL_MS = 200L
    }
}
