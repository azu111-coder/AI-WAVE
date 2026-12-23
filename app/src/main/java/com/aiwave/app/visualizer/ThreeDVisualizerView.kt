package com.aiwave.app.visualizer

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

/**
 * GPU visualizer. Audio magnitudes are smoothed on the GL thread so every
 * scene reacts to the same real FFT envelope without UI-thread allocations.
 */
class ThreeDVisualizerView(context: Context) : GLSurfaceView(context) {
    private val sceneRenderer = ThreeDSceneRenderer()

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(sceneRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        setZOrderOnTop(false)
    }

    fun setAudioLevels(levels: FloatArray) = sceneRenderer.setAudioLevels(levels)
    fun setScene(mode: VisualizerMode) = sceneRenderer.setScene(mode)
}

private class ThreeDSceneRenderer : GLSurfaceView.Renderer {
    @Volatile private var audio = FloatArray(64) { 0.015f }
    @Volatile private var scene = VisualizerMode.TUNNEL_3D
    private val smoothed = FloatArray(64) { 0.015f }
    private val peaks = FloatArray(64) { 0.015f }
    private var program = 0
    private var positionHandle = 0
    private var matrixHandle = 0
    private var colorHandle = 0
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val vp = FloatArray(16)
    private val mvp = FloatArray(16)
    private var startNanos = System.nanoTime()
    // Liquid mesh needs more than 48k floats; leave headroom for every scene.
    private val vertices = FloatArray(65536)
    private var vertexCount = 0
    private lateinit var vertexBuffer: FloatBuffer

    fun setAudioLevels(levels: FloatArray) {
        audio = levels.copyOf(64)
    }

    fun setScene(mode: VisualizerMode) {
        scene = mode
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.008f, 0.018f, 0.014f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        vertexBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()

        val vertexShader = """
            attribute vec3 aPosition;
            uniform mat4 uMvp;
            void main() {
                gl_Position = uMvp * vec4(aPosition, 1.0);
                gl_PointSize = 2.4;
            }
        """.trimIndent()
        val fragmentShader = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """.trimIndent()

        program = linkProgram(vertexShader, fragmentShader)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        matrixHandle = GLES20.glGetUniformLocation(program, "uMvp")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w.coerceAtLeast(1), h.coerceAtLeast(1))
        Matrix.perspectiveM(projection, 0, 58f, w.coerceAtLeast(1).toFloat() / h.coerceAtLeast(1), 0.1f, 80f)
        Matrix.setLookAtM(view, 0, 0f, 0f, 8.5f, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (program == 0) return

        val raw = audio
        var bass = 0f
        var mids = 0f
        var treble = 0f
        for (i in smoothed.indices) {
            val target = raw[i].coerceIn(0f, 1f)
            // Fast attack, slower release: responsive but visually fluid.
            val coefficient = if (target > smoothed[i]) 0.38f else 0.105f
            smoothed[i] += (target - smoothed[i]) * coefficient
            peaks[i] = if (smoothed[i] >= peaks[i]) smoothed[i] else (peaks[i] - 0.0065f).coerceAtLeast(smoothed[i])

            when (i) {
                in 0..7 -> bass += smoothed[i]
                in 8..31 -> mids += smoothed[i]
                else -> treble += smoothed[i]
            }
        }
        bass = (bass / 8f).coerceIn(0f, 1f)
        mids = (mids / 24f).coerceIn(0f, 1f)
        treble = (treble / 32f).coerceIn(0f, 1f)

        val t = (System.nanoTime() - startNanos) / 1_000_000_000f
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, t * (7f + bass * 8f), 0f, 1f, 0f)
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(matrixHandle, 1, false, mvp, 0)

        when (scene) {
            VisualizerMode.GALAXY_3D, VisualizerMode.PARTICLES -> drawGalaxy(t, bass, mids, treble)
            VisualizerMode.LIQUID_3D, VisualizerMode.WAVE -> drawLiquid(t, bass, mids)
            VisualizerMode.DIGITAL_WORLD, VisualizerMode.MATRIX -> drawDigitalWorld(t, bass, mids)
            VisualizerMode.ORBITAL_3D, VisualizerMode.VINYL -> drawOrbit(t, bass, treble)
            VisualizerMode.SPECTRUM, VisualizerMode.DUAL_VU -> drawSpectrum(bass)
            VisualizerMode.OFF -> Unit
            else -> drawTunnel(t, bass, mids, treble)
        }
    }

    private fun begin() { vertexCount = 0 }

    private fun vertex(x: Float, y: Float, z: Float) {
        if (vertexCount + 3 <= vertices.size) {
            vertices[vertexCount++] = x
            vertices[vertexCount++] = y
            vertices[vertexCount++] = z
        }
    }

    private fun line(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) {
        vertex(ax, ay, az)
        vertex(bx, by, bz)
    }

    private fun flush(mode: Int, r: Float, g: Float, b: Float, alpha: Float = 0.9f) {
        if (vertexCount == 0) return
        vertexBuffer.clear()
        vertexBuffer.put(vertices, 0, vertexCount)
        vertexBuffer.position(0)
        GLES20.glUniform4f(colorHandle, r, g, b, alpha)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 12, vertexBuffer)
        GLES20.glDrawArrays(mode, 0, vertexCount / 3)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun drawTunnel(t: Float, bass: Float, mids: Float, treble: Float) {
        begin()
        val rings = 23
        val sides = 48
        for (ring in 0 until rings) {
            val z = -ring * 1.15f + ((t * (1.8f + bass * 2.5f)) % 1.15f)
            val band = smoothed[(ring * 2).coerceIn(0, 63)]
            val pulse = 1f + (bass * 0.16f + band * 0.18f) * sin(t * 7f - ring * 0.45f)
            val radius = (0.65f + ring * 0.115f) * pulse
            for (s in 0 until sides) {
                val a1 = s * (2f * PI.toFloat() / sides) + t * 0.16f
                val a2 = (s + 1) * (2f * PI.toFloat() / sides) + t * 0.16f
                line(cos(a1) * radius, sin(a1) * radius, z, cos(a2) * radius, sin(a2) * radius, z)
                if (ring < rings - 1 && s % 3 == 0) {
                    val nextZ = z - 1.15f
                    line(
                        cos(a1) * radius, sin(a1) * radius, z,
                        cos(a1) * (radius + 0.115f) * (1f + bass * 0.12f),
                        sin(a1) * (radius + 0.115f) * (1f + bass * 0.12f), nextZ
                    )
                }
            }
        }
        flush(GLES20.GL_LINES, 0.18f + treble * 0.15f, 0.72f + mids * 0.28f, 0.38f + mids * 0.35f, 0.76f)

        begin()
        for (i in 0 until 260) {
            val a = i * 2.39996f + t * 0.25f
            val z = -((i * 0.47f + t * (1.5f + bass * 1.4f)) % 25f)
            val radius = 0.4f + (i % 11) * 0.19f + smoothed[i % 64] * 0.5f
            vertex(cos(a) * radius, sin(a) * radius, z)
        }
        flush(GLES20.GL_POINTS, 0.25f + treble * 0.2f, 0.82f, 1f, 0.88f)
    }

    private fun drawGalaxy(t: Float, bass: Float, mids: Float, treble: Float) {
        begin()
        val count = 1800
        for (i in 0 until count) {
            val f = i / count.toFloat()
            val arm = i % 5
            val angle = f * 18f + arm * (2f * PI.toFloat() / 5f) + t * (0.16f + bass * 0.25f)
            val audioBand = smoothed[(i / 29).coerceIn(0, 63)]
            val radius = 0.12f + f * 4.7f + (bass * 0.2f + audioBand * 0.22f) * sin(t * 5f + i)
            val z = sin(angle * 0.7f + t * 0.3f) * (0.18f + f * (0.8f + mids * 0.35f))
            vertex(cos(angle) * radius, sin(angle) * radius * 0.72f, z)
        }
        flush(GLES20.GL_POINTS, 0.28f + treble * 0.25f, 0.72f + mids * 0.2f, 1f, 0.9f)

        begin()
        for (i in 0 until 5) {
            val a = t * 0.25f + i * (2f * PI.toFloat() / 5f)
            val r = 1.2f + bass * 0.5f
            line(0f, 0f, 0f, cos(a) * r, sin(a) * r, 0.2f)
        }
        flush(GLES20.GL_LINES, 0.22f, 1f, 0.58f, 0.55f)
    }

    private fun drawLiquid(t: Float, bass: Float, mids: Float) {
        begin()
        val rows = 34
        val cols = 90
        for (row in 0 until rows) {
            val z = (row - rows / 2f) * 0.22f
            for (col in 0 until cols - 1) {
                val x1 = (col - cols / 2f) * 0.105f
                val x2 = (col + 1 - cols / 2f) * 0.105f
                val band = smoothed[(col * 64 / cols).coerceIn(0, 63)]
                val amplitude = 0.18f + mids * 0.35f + band * 0.35f
                val y1 = sin(x1 * 1.7f + t * 1.5f + z) * amplitude +
                    cos(z * 2.4f - t * 1.1f) * (0.12f + bass * 0.45f)
                val y2 = sin(x2 * 1.7f + t * 1.5f + z) * amplitude +
                    cos(z * 2.4f - t * 1.1f) * (0.12f + bass * 0.45f)
                line(x1, y1, z, x2, y2, z)
            }
        }
        flush(GLES20.GL_LINES, 0.12f, 0.78f + mids * 0.2f, 0.56f + bass * 0.25f, 0.9f)
    }

    private fun drawDigitalWorld(t: Float, bass: Float, mids: Float) {
        begin()
        val grid = 42
        for (i in 0 until grid) {
            val x = (i - grid / 2f) * 0.22f
            for (j in 0 until grid - 1) {
                val z1 = -j * 0.22f + 2.5f
                val z2 = -(j + 1) * 0.22f + 2.5f
                val band = smoothed[(i * 64 / grid).coerceIn(0, 63)]
                val amplitude = 0.18f + bass * 0.35f + band * 0.55f
                val y1 = sin(x * 1.1f + t * 0.7f) * cos(z1 * 0.8f + t) * amplitude
                val y2 = sin(x * 1.1f + t * 0.7f) * cos(z2 * 0.8f + t) * amplitude
                line(x, y1, z1, x, y2, z2)
            }
        }
        flush(GLES20.GL_LINES, 0.18f, 0.78f + mids * 0.2f, 0.55f + bass * 0.3f, 0.86f)
    }

    private fun drawOrbit(t: Float, bass: Float, treble: Float) {
        begin()
        for (ring in 0 until 7) {
            val band = smoothed[(ring * 8).coerceIn(0, 63)]
            val radius = 0.55f + ring * 0.42f + (bass * 0.12f + band * 0.15f) * sin(t * 5f + ring)
            val tilt = ring * 0.19f + t * (0.12f + treble * 0.08f)
            for (i in 0 until 128) {
                val a1 = i * 2f * PI.toFloat() / 128f
                val a2 = (i + 1) * 2f * PI.toFloat() / 128f
                val x1 = cos(a1) * radius
                val y1 = sin(a1) * radius * cos(tilt)
                val z1 = sin(a1) * radius * sin(tilt)
                val x2 = cos(a2) * radius
                val y2 = sin(a2) * radius * cos(tilt)
                val z2 = sin(a2) * radius * sin(tilt)
                line(x1, y1, z1, x2, y2, z2)
            }
        }
        flush(GLES20.GL_LINES, 0.22f + treble * 0.3f, 0.78f, 0.9f, 0.86f)
        begin()
        vertex(0f, 0f, 0f)
        flush(GLES20.GL_POINTS, 0.35f, 1f, 0.62f, 1f)
    }

    private fun drawSpectrum(bass: Float) {
        begin()
        for (i in 0 until 64) {
            val x = (i - 32f) * 0.13f
            val level = smoothed[i].coerceIn(0.02f, 1f)
            val peak = peaks[i].coerceIn(level, 1f)
            val h = 0.12f + level * (1.1f + bass * 0.6f)
            val peakY = -1.8f + 0.12f + peak * (1.1f + bass * 0.6f)
            val z = -((i % 4) * 0.18f)
            line(x, -1.8f, z, x, -1.8f + h, z)
            line(x - 0.035f, peakY, z, x + 0.035f, peakY, z)
        }
        flush(GLES20.GL_LINES, 0.18f, 1f, 0.52f, 0.94f)
    }

    private fun linkProgram(vertexSource: String, fragmentSource: String): Int {
        fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                val error = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                throw IllegalStateException("3D shader compile failed: $error")
            }
            return shader
        }

        val vertex = compile(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val linked = GLES20.glCreateProgram()
        GLES20.glAttachShader(linked, vertex)
        GLES20.glAttachShader(linked, fragment)
        GLES20.glLinkProgram(linked)
        val status = IntArray(1)
        GLES20.glGetProgramiv(linked, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vertex)
        GLES20.glDeleteShader(fragment)
        if (status[0] == 0) {
            throw IllegalStateException("3D shader link failed: " + GLES20.glGetProgramInfoLog(linked))
        }
        return linked
    }
}
