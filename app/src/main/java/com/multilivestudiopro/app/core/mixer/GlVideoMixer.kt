package com.multilivestudiopro.app.core.mixer

import android.graphics.Bitmap
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

enum class CameraSource { CAM1, CAM2, CAM3, PHONE }
enum class TransitionMode { CUT, FADE }

data class LogoOverlayConfig(
    val bitmap: Bitmap? = null,
    val x: Float = 0.04f,
    val y: Float = 0.05f,
    val scale: Float = 0.16f,
    val opacity: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val visible: Boolean = true
)

data class TextOverlayLayer(
    val id: String,
    val text: String,
    val x: Float = 0.05f,
    val y: Float = 0.80f,
    val textSizeSp: Float = 24f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val bgColorArgb: Int = 0xAA0B0D10.toInt(),
    val opacity: Float = 1.0f,
    val visible: Boolean = true
)

/**
 * Single OpenGL ES 2.0 Video Mixer.
 * Accepts external OES textures for CAM 1, CAM 2, CAM 3, and PHONE without restarting
 * the downstream MediaCodec encoder or RTMP session during camera switches.
 *
 * Outputs identical composited frames to:
 * 1) Program Preview Surface
 * 2) MediaCodec Hardware Encoder Surface (Live RTMP / Relay)
 * 3) MediaMuxer Local Recording Surface
 */
class GlVideoMixer {

    @Volatile var activeSource: CameraSource = CameraSource.PHONE
    @Volatile var previousSource: CameraSource = CameraSource.CAM1
    @Volatile var transitionMode: TransitionMode = TransitionMode.FADE
    @Volatile var fadeDurationMs: Long = 450L

    private var transitionStartMs: Long = 0L
    private var inTransition: Boolean = false

    private var programId: Int = 0
    private var logoTextureId: Int = 0

    private val quadVertices: FloatBuffer = ByteBuffer
        .allocateDirect(4 * 2 * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
            position(0)
        }

    fun switchTo(target: CameraSource, mode: TransitionMode = transitionMode) {
        if (target == activeSource) return
        previousSource = activeSource
        activeSource = target
        transitionMode = mode
        if (mode == TransitionMode.FADE) {
            transitionStartMs = System.currentTimeMillis()
            inTransition = true
        } else {
            inTransition = false
        }
    }

    fun computeTransitionAlpha(): Float {
        if (!inTransition || transitionMode == TransitionMode.CUT) return 1f
        val elapsed = System.currentTimeMillis() - transitionStartMs
        val progress = (elapsed.toFloat() / fadeDurationMs.coerceAtLeast(50L)).coerceIn(0f, 1f)
        if (progress >= 1f) inTransition = false
        return progress
    }

    fun initGl() {
        val vertexShader = """
            attribute vec4 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = aTexCoord;
            }
        """.trimIndent()

        val fragmentShader = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES uTexA;
            uniform samplerExternalOES uTexB;
            uniform float uBlend;
            void main() {
                vec4 cA = texture2D(uTexA, vTexCoord);
                vec4 cB = texture2D(uTexB, vTexCoord);
                gl_FragColor = mix(cA, cB, uBlend);
            }
        """.trimIndent()

        programId = buildProgram(vertexShader, fragmentShader)
    }

    fun drawFrame(oesTextures: Map<CameraSource, Int>, viewportWidth: Int, viewportHeight: Int) {
        GLES20.glViewport(0, 0, viewportWidth, viewportHeight)
        GLES20.glClearColor(0.043f, 0.051f, 0.063f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val texA = oesTextures[previousSource] ?: return
        val texB = oesTextures[activeSource] ?: texA
        val blend = computeTransitionAlpha()

        GLES20.glUseProgram(programId)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texA)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(programId, "uTexA"), 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texB)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(programId, "uTexB"), 1)

        GLES20.glUniform1f(GLES20.glGetUniformLocation(programId, "uBlend"), blend)

        val posLoc = GLES20.glGetAttribLocation(programId, "aPosition")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, quadVertices)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(posLoc)
    }

    fun uploadLogoBitmap(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        logoTextureId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, logoTextureId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return logoTextureId
    }

    private fun buildProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fsSrc)
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        return shader
    }
}
