package com.retrosnap.gl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log
import com.retrosnap.R
import com.retrosnap.model.FilterSettings
import com.retrosnap.model.LargeFormatMath
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.min

/**
 * Single-shot headless GPU filter used for the full-resolution JPEG.
 *
 * The source bitmap is processed in overlapping tiles. That keeps memory usage
 * bounded on 48-108 MP sensors while still rendering every original pixel
 * through the exact same GLSL math as the live preview. The 24 px overlap gives
 * the soft-focus taps valid neighbours at tile seams.
 */
object GpuFilterProcessor {

    private const val TAG = "GpuFilterProcessor"
    private const val TILE = 2048
    private const val BASE_MARGIN = 24
    private const val PLATE_MARGIN = 96

    fun apply(
        input: Bitmap,
        settings: FilterSettings,
        seed: Int = 0,
        context: Context
    ): Bitmap {
        require(input.width > 0 && input.height > 0)
        val source = if (input.config == Bitmap.Config.ARGB_8888) {
            input
        } else {
            input.copy(Bitmap.Config.ARGB_8888, false)
                ?: throw IllegalArgumentException("Cannot convert bitmap to ARGB_8888")
        }

        val renderer = OffscreenRenderer()
        try {
            return renderer.render(source, settings, seed, context)
        } finally {
            renderer.release()
            if (source !== input) source.recycle()
        }
    }

    private class OffscreenRenderer {
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var config: EGLConfig? = null
        private var program = 0
        private var textureId = 0
        private var noiseTextureId = 0
        private val noiseTextureSize = 256
        private var vertexBuffer: FloatBuffer? = null
        private var tileSize = TILE
        private var maxTextureSize = TILE
        private var margin = BASE_MARGIN

        fun render(
            input: Bitmap,
            settings: FilterSettings,
            seed: Int,
            context: Context
        ): Bitmap {
            margin = if (LargeFormatMath.requiresEnhanced(settings)) {
                PLATE_MARGIN
            } else {
                BASE_MARGIN
            }
            initEgl()
            initGl(context)

            val out = Bitmap.createBitmap(input.width, input.height, Bitmap.Config.ARGB_8888)
            val cols = (input.width + tileSize - 1) / tileSize
            val rows = (input.height + tileSize - 1) / tileSize

            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    val x0 = col * tileSize
                    val y0 = row * tileSize
                    val x1 = min(x0 + tileSize, input.width)
                    val y1 = min(y0 + tileSize, input.height)
                    renderTile(input, out, x0, y0, x1, y1, settings, seed)
                }
            }
            return out
        }

        private fun initEgl() {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == EGL14.EGL_NO_DISPLAY) error("No EGL display")
            val version = IntArray(2)
            if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
                error("eglInitialize failed")
            }

            val attribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 0,
                EGL14.EGL_STENCIL_SIZE, 0,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, count, 0) ||
                count[0] == 0
            ) {
                error("No EGL config")
            }
            config = configs[0]

            context = EGL14.eglCreateContext(
                display,
                config,
                EGL14.EGL_NO_CONTEXT,
                intArrayOf(
                    EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                    EGL14.EGL_NONE
                ),
                0
            )
            if (context == EGL14.EGL_NO_CONTEXT) error("eglCreateContext failed")

            val pbufferSize = TILE + margin * 2
            surface = EGL14.eglCreatePbufferSurface(
                display,
                config,
                intArrayOf(
                    EGL14.EGL_WIDTH, pbufferSize,
                    EGL14.EGL_HEIGHT, pbufferSize,
                    EGL14.EGL_NONE
                ),
                0
            )
            if (surface == EGL14.EGL_NO_SURFACE) error("eglCreatePbufferSurface failed")
            if (!EGL14.eglMakeCurrent(display, surface, surface, context)) {
                error("eglMakeCurrent failed")
            }
        }

        private fun initGl(context: Context) {
            val max = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, max, 0)
            maxTextureSize = max[0].coerceAtLeast(1024)
            // Expanded tiles carry MARGIN pixels of overlap on each side; never
            // exceed GL_MAX_TEXTURE_SIZE for that expanded bitmap.
            tileSize = min(TILE, maxTextureSize - margin * 2).coerceAtLeast(256)

            program = createProgram(
                FilterShader.OFFSCREEN_VERTEX,
                FilterShader.OFFSCREEN_FRAGMENT
            )
            vertexBuffer = createVertexBuffer()
            createNoiseTexture(context)

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            textureId = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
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
            GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
            GLES20.glDisable(GLES20.GL_BLEND)
            GLES20.glDisable(GLES20.GL_DITHER)
        }

        private fun renderTile(
            input: Bitmap,
            output: Bitmap,
            x0: Int,
            y0: Int,
            x1: Int,
            y1: Int,
            settings: FilterSettings,
            seed: Int
        ) {
            val sx = (x0 - margin).coerceAtLeast(0)
            val sy = (y0 - margin).coerceAtLeast(0)
            val ex = (x1 + margin).coerceAtMost(input.width)
            val ey = (y1 + margin).coerceAtMost(input.height)
            val ew = ex - sx
            val eh = ey - sy
            if (ew <= 0 || eh <= 0) return

            val subset = Bitmap.createBitmap(input, sx, sy, ew, eh)
            try {
                if (!subset.isRecycled) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, subset, 0)
                }
            } finally {
                if (subset !== input) subset.recycle()
            }

            GLES20.glViewport(0, 0, ew, eh)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)

            setUniform2f("uFullSize", input.width.toFloat(), input.height.toFloat())
            setUniform2f("uTileOrigin", sx.toFloat(), sy.toFloat())
            setUniform2f("uTileSize", ew.toFloat(), eh.toFloat())
            applyFilterUniforms(
                settings = settings,
                seed = seed,
                fullWidth = input.width,
                fullHeight = input.height
            )

            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTexture"), 0)
            bindNoiseTexture()

            val buffer = vertexBuffer ?: error("No vertex buffer")
            buffer.position(0)
            val position = GLES20.glGetAttribLocation(program, "aPosition")
            val texCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
            GLES20.glEnableVertexAttribArray(position)
            GLES20.glVertexAttribPointer(
                position, 2, GLES20.GL_FLOAT, false, STRIDE, buffer
            )
            buffer.position(2)
            GLES20.glEnableVertexAttribArray(texCoord)
            GLES20.glVertexAttribPointer(
                texCoord, 2, GLES20.GL_FLOAT, false, STRIDE, buffer
            )
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisableVertexAttribArray(position)
            GLES20.glDisableVertexAttribArray(texCoord)

            val byteCount = ew * eh * 4
            val pixels = ByteBuffer
                .allocateDirect(byteCount)
                .order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(
                0,
                0,
                ew,
                eh,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                pixels
            )
            copyVisibleTile(
                source = pixels,
                sourceWidth = ew,
                sourceHeight = eh,
                sourceX = x0 - sx,
                sourceY = y0 - sy,
                visibleWidth = x1 - x0,
                visibleHeight = y1 - y0,
                destination = output,
                destinationX = x0,
                destinationY = y0
            )
        }

        private fun createNoiseTexture(context: Context) {
            val bitmap = try {
                BitmapFactory.decodeResource(
                    context.resources,
                    R.drawable.filter_blue_noise
                )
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
            GLES20.glUniform1i(
                GLES20.glGetUniformLocation(program, "uNoiseTexture"),
                1
            )
            GLES20.glUniform1f(
                GLES20.glGetUniformLocation(program, "uNoiseSize"),
                noiseTextureSize.toFloat()
            )
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        }

        private fun copyVisibleTile(
            source: ByteBuffer,
            sourceWidth: Int,
            sourceHeight: Int,
            sourceX: Int,
            sourceY: Int,
            visibleWidth: Int,
            visibleHeight: Int,
            destination: Bitmap,
            destinationX: Int,
            destinationY: Int
        ) {
            val out = IntArray(visibleWidth * visibleHeight)
            var index = 0
            for (row in 0 until visibleHeight) {
                val sourceRow = sourceY + row
                if (sourceRow >= sourceHeight) break
                var position = (sourceRow * sourceWidth + sourceX) * 4
                for (col in 0 until visibleWidth) {
                    val r = source.get(position).toInt() and 0xFF
                    val g = source.get(position + 1).toInt() and 0xFF
                    val b = source.get(position + 2).toInt() and 0xFF
                    out[index++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    position += 4
                }
            }
            destination.setPixels(out, 0, visibleWidth, destinationX, destinationY, visibleWidth, visibleHeight)
        }

        private fun applyFilterUniforms(
            settings: FilterSettings,
            seed: Int,
            fullWidth: Int,
            fullHeight: Int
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
            val aspect = fullWidth.toFloat() / fullHeight.coerceAtLeast(1)
            setUniform4f(
                "uPlateParams",
                if (LargeFormatMath.requiresEnhanced(settings)) 1f else 0f,
                aspect,
                aspect,
                1f / fullHeight.coerceAtLeast(1)
            )
            setUniform2f(
                "uSeed",
                LargeFormatMath.seedX(seed),
                LargeFormatMath.seedY(seed)
            )
        }

        private fun setUniform4f(
            name: String,
            a: Float,
            b: Float,
            c: Float,
            d: Float
        ) {
            GLES20.glUniform4f(
                GLES20.glGetUniformLocation(program, name),
                a, b, c, d
            )
        }

        private fun setUniform1f(name: String, value: Float) {
            GLES20.glUniform1f(GLES20.glGetUniformLocation(program, name), value)
        }

        private fun setUniform2f(name: String, x: Float, y: Float) {
            GLES20.glUniform2f(GLES20.glGetUniformLocation(program, name), x, y)
        }

        private fun setUniform3f(name: String, x: Float, y: Float, z: Float) {
            GLES20.glUniform3f(GLES20.glGetUniformLocation(program, name), x, y, z)
        }

        private fun createVertexBuffer(): FloatBuffer {
            val vertices = floatArrayOf(
                -1f, -1f, 0f, 0f,
                1f, -1f, 1f, 0f,
                -1f, 1f, 0f, 1f,
                1f, 1f, 1f, 1f
            )
            val buffer = ByteBuffer
                .allocateDirect(vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            buffer.put(vertices).position(0)
            return buffer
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

        fun release() {
            try {
                if (display != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(
                        display,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_SURFACE,
                        EGL14.EGL_NO_CONTEXT
                    )
                }
                if (program != 0) {
                    GLES20.glDeleteProgram(program)
                    program = 0
                }
                if (textureId != 0) {
                    val textures = intArrayOf(textureId)
                    GLES20.glDeleteTextures(1, textures, 0)
                    textureId = 0
                }
                if (noiseTextureId != 0) {
                    val textures = intArrayOf(noiseTextureId)
                    GLES20.glDeleteTextures(1, textures, 0)
                    noiseTextureId = 0
                }
                if (display != EGL14.EGL_NO_DISPLAY) {
                    if (surface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglDestroySurface(display, surface)
                    }
                    if (context != EGL14.EGL_NO_CONTEXT) {
                        EGL14.eglDestroyContext(display, context)
                    }
                    EGL14.eglTerminate(display)
                }
            } catch (e: Exception) {
                Log.w(TAG, "EGL cleanup failed", e)
            } finally {
                display = EGL14.EGL_NO_DISPLAY
                context = EGL14.EGL_NO_CONTEXT
                surface = EGL14.EGL_NO_SURFACE
            }
        }
    }

    private const val EGL_OPENGL_ES2_BIT = 4
    private const val STRIDE = 4 * 4
}
