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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * GPU accelerated Aurora-style visualizer.
 * All eight scenes use the same live FFT envelope from Android's audio session.
 * This intentionally uses 2D Aurora-inspired effects, not the previous pseudo-3D scenes.
 */
class AuroraVisualizerView(context: Context) : GLSurfaceView(context) {
    private val renderer = AuroraSceneRenderer()

    init {
        setEGLContextClientVersion(2)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        setZOrderOnTop(false)
    }

    fun setAudioLevels(levels: FloatArray) = renderer.setAudioLevels(levels)
    fun setScene(mode: VisualizerMode) = renderer.setScene(mode)
    fun setAccentColor(r: Float, g: Float, b: Float) = renderer.setAccentColor(r, g, b)
}

private class AuroraSceneRenderer : GLSurfaceView.Renderer {
    @Volatile private var audio = FloatArray(64) { 0.01f }
    @Volatile private var scene = VisualizerMode.AURORA
    private val smooth = FloatArray(64) { 0.01f }
    private val peak = FloatArray(64) { 0.01f }
    private val vertices = FloatArray(24000)
    private var count = 0
    private lateinit var buffer: FloatBuffer
    private var program = 0
    private var positionHandle = 0
    private var matrixHandle = 0
    private var colorHandle = 0
    private val projection = FloatArray(16)
    private val identity = FloatArray(16)
    private var startNanos = System.nanoTime()
    @Volatile private var accentR = 0.92f
    @Volatile private var accentG = 0.96f
    @Volatile private var accentB = 0.98f

    fun setAudioLevels(levels: FloatArray) { audio = levels.copyOf(64) }
    fun setScene(mode: VisualizerMode) { scene = mode }
    fun setAccentColor(r: Float, g: Float, b: Float) {
        accentR = r.coerceIn(0f, 1f)
        accentG = g.coerceIn(0f, 1f)
        accentB = b.coerceIn(0f, 1f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.004f, 0.012f, 0.009f, 1f)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        GLES20.glLineWidth(1.5f)
        buffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer()

        val vertexShader = """
            attribute vec3 aPosition;
            uniform mat4 uMatrix;
            void main() {
                gl_Position = uMatrix * vec4(aPosition, 1.0);
                gl_PointSize = 3.0;
            }
        """.trimIndent()
        val fragmentShader = """
            precision mediump float;
            uniform vec4 uColor;
            void main() { gl_FragColor = uColor; }
        """.trimIndent()
        program = linkProgram(vertexShader, fragmentShader)
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        matrixHandle = GLES20.glGetUniformLocation(program, "uMatrix")
        colorHandle = GLES20.glGetUniformLocation(program, "uColor")
        Matrix.setIdentityM(identity, 0)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1))
        Matrix.orthoM(projection, 0, -1.05f, 1.05f, -1.05f, 1.05f, -1f, 1f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        if (program == 0) return
        val input = audio
        var bass = 0f
        var mids = 0f
        var highs = 0f
        for (i in smooth.indices) {
            val target = input[i].coerceIn(0f, 1f)
            val attack = if (target > smooth[i]) 0.42f else 0.095f
            smooth[i] += (target - smooth[i]) * attack
            peak[i] = if (smooth[i] >= peak[i]) smooth[i]
                else (peak[i] - 0.008f).coerceAtLeast(smooth[i])
            when (i) {
                in 0..7 -> bass += smooth[i]
                in 8..31 -> mids += smooth[i]
                else -> highs += smooth[i]
            }
        }
        bass = (bass / 8f).coerceIn(0f, 1f)
        mids = (mids / 24f).coerceIn(0f, 1f)
        highs = (highs / 32f).coerceIn(0f, 1f)
        val time = (System.nanoTime() - startNanos) / 1_000_000_000f

        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(matrixHandle, 1, false, projection, 0)
        when (scene) {
            VisualizerMode.OFF -> Unit
            VisualizerMode.SPECTRUM_BARS -> drawSpectrumBars(bass)
            VisualizerMode.SPECTRUM_RINGS -> drawSpectrumRings(time, bass, highs)
            VisualizerMode.AURORA -> drawAurora(time, bass, mids, highs)
            VisualizerMode.LIQUID_WAVE -> drawLiquidWave(time, bass, mids)
            VisualizerMode.RIBBON_WAVES -> drawRibbonWaves(time, bass, mids, highs)
            VisualizerMode.CIRCLE_EQ -> drawCircleEq(time, bass, highs)
            VisualizerMode.DANCER_SPECTRUM -> drawDancerSpectrum(bass)
            VisualizerMode.MAGMA_FLOW -> drawMagmaFlow(time, bass, mids)
        }
    }

    private fun begin() { count = 0 }
    private fun vertex(x: Float, y: Float) {
        if (count + 3 <= vertices.size) {
            vertices[count++] = x
            vertices[count++] = y
            vertices[count++] = 0f
        }
    }
    private fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        vertex(x1, y1); vertex(x2, y2)
    }
    private fun flush(mode: Int, r: Float, g: Float, b: Float, alpha: Float = 0.85f, width: Float = 1.5f) {
        if (count == 0) return
        buffer.clear()
        buffer.put(vertices, 0, count)
        buffer.position(0)
        val themedR = r * 0.24f + accentR * 0.76f
        val themedG = g * 0.24f + accentG * 0.76f
        val themedB = b * 0.24f + accentB * 0.76f
        GLES20.glUniform4f(colorHandle, themedR, themedG, themedB, alpha)
        GLES20.glLineWidth(width)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 12, buffer)
        GLES20.glDrawArrays(mode, 0, count / 3)
        GLES20.glDisableVertexAttribArray(positionHandle)
    }

    private fun drawSpectrumBars(bass: Float) {
        begin()
        for (i in 0 until 64) {
            val x = -0.96f + i * 0.0305f
            val h = 0.035f + smooth[i] * (0.72f + bass * 0.16f)
            line(x, -0.82f, x, -0.82f + h)
            val py = -0.82f + peak[i] * 0.88f
            line(x - 0.009f, py, x + 0.009f, py)
        }
        flush(GLES20.GL_LINES, 0.22f, 1f, 0.58f, 0.9f, 2.0f)
        begin()
        for (i in 0 until 64) {
            val x = -0.96f + i * 0.0305f
            val h = 0.035f + smooth[i] * (0.72f + bass * 0.16f)
            line(x, -0.82f, x, -0.82f + h)
        }
        flush(GLES20.GL_LINES, 0.45f, 1f, 0.78f, 0.24f, 5.0f)
    }

    private fun drawSpectrumRings(t: Float, bass: Float, highs: Float) {
        for (ring in 0 until 4) {
            begin()
            val base = 0.20f + ring * 0.145f
            for (i in 0 until 160) {
                val a1 = i * 2f * PI.toFloat() / 160f
                val a2 = (i + 1) * 2f * PI.toFloat() / 160f
                val band = smooth[(i * 64 / 160 + ring * 7) % 64]
                val r1 = base + band * (0.10f + bass * 0.09f)
                val band2 = smooth[((i + 1) * 64 / 160 + ring * 7) % 64]
                val r2 = base + band2 * (0.10f + bass * 0.09f)
                line(cos(a1 + t * 0.04f) * r1, sin(a1 + t * 0.04f) * r1,
                    cos(a2 + t * 0.04f) * r2, sin(a2 + t * 0.04f) * r2)
            }
            flush(GLES20.GL_LINES, 0.12f + ring * 0.07f, 0.72f + highs * 0.2f, 0.52f + ring * 0.08f, 0.75f, 1.5f + ring * 0.25f)
        }
    }

    private fun drawAurora(t: Float, bass: Float, mids: Float, highs: Float) {
        for (layer in 0 until 7) {
            begin()
            for (i in 0 until 150) {
                val x1 = -1f + i * (2f / 150f)
                val x2 = x1 + 2f / 150f
                val b1 = smooth[(i * 64 / 150 + layer * 5) % 64]
                val b2 = smooth[((i + 1) * 64 / 150 + layer * 5) % 64]
                val amp = 0.07f + mids * 0.10f + bass * 0.08f
                val offset = -0.38f + layer * 0.105f
                val y1 = offset + sin(x1 * (3.2f + layer * 0.18f) + t * (0.42f + layer * 0.035f)) * amp + b1 * 0.12f
                val y2 = offset + sin(x2 * (3.2f + layer * 0.18f) + t * (0.42f + layer * 0.035f)) * amp + b2 * 0.12f
                line(x1, y1, x2, y2)
            }
            val color = layer / 6f
            flush(GLES20.GL_LINES, 0.08f + color * 0.10f, 0.45f + highs * 0.22f, 0.38f + color * 0.22f, 0.18f + layer * 0.055f, 3.0f)
            begin()
            for (i in 0 until 150) {
                val x1 = -1f + i * (2f / 150f)
                val x2 = x1 + 2f / 150f
                val b1 = smooth[(i * 64 / 150 + layer * 5) % 64]
                val b2 = smooth[((i + 1) * 64 / 150 + layer * 5) % 64]
                val amp = 0.07f + mids * 0.10f + bass * 0.08f
                val offset = -0.38f + layer * 0.105f
                line(x1, offset + sin(x1 * (3.2f + layer * 0.18f) + t * (0.42f + layer * 0.035f)) * amp + b1 * 0.12f,
                    x2, offset + sin(x2 * (3.2f + layer * 0.18f) + t * (0.42f + layer * 0.035f)) * amp + b2 * 0.12f)
            }
            flush(GLES20.GL_LINES, 0.28f, 0.95f, 0.68f, 0.52f, 1.2f)
        }
    }

    private fun drawLiquidWave(t: Float, bass: Float, mids: Float) {
        for (layer in 0 until 5) {
            begin()
            for (i in 0 until 180) {
                val x1 = -1f + i * (2f / 180f)
                val x2 = x1 + 2f / 180f
                val b1 = smooth[(i * 64 / 180 + layer * 9) % 64]
                val b2 = smooth[((i + 1) * 64 / 180 + layer * 9) % 64]
                val base = (layer - 2) * 0.15f
                val y1 = base + sin(x1 * 5.1f + t * (0.8f + layer * 0.08f)) * (0.08f + bass * 0.11f) + (b1 - 0.2f) * (0.20f + mids * 0.12f)
                val y2 = base + sin(x2 * 5.1f + t * (0.8f + layer * 0.08f)) * (0.08f + bass * 0.11f) + (b2 - 0.2f) * (0.20f + mids * 0.12f)
                line(x1, y1, x2, y2)
            }
            flush(GLES20.GL_LINES, 0.10f + layer * 0.035f, 0.62f + layer * 0.055f, 0.48f + layer * 0.07f, 0.56f, 2.2f)
        }
    }

    private fun drawRibbonWaves(t: Float, bass: Float, mids: Float, highs: Float) {
        for (layer in 0 until 9) {
            begin()
            for (i in 0 until 180) {
                val x1 = -1f + i * (2f / 180f)
                val x2 = x1 + 2f / 180f
                val band1 = smooth[(i * 64 / 180 + layer * 6) % 64]
                val band2 = smooth[((i + 1) * 64 / 180 + layer * 6) % 64]
                val phase = t * (0.48f + layer * 0.045f) + layer * 0.52f
                val scale = 0.08f + mids * 0.12f + bass * 0.06f
                val y1 = (layer - 4) * 0.12f + sin(x1 * (2.8f + layer * 0.10f) + phase) * scale + (band1 - 0.3f) * 0.13f
                val y2 = (layer - 4) * 0.12f + sin(x2 * (2.8f + layer * 0.10f) + phase) * scale + (band2 - 0.3f) * 0.13f
                line(x1, y1, x2, y2)
            }
            flush(GLES20.GL_LINES, 0.12f + layer * 0.025f, 0.58f + highs * 0.25f, 0.42f + layer * 0.045f, 0.42f, 2.4f)
        }
    }

    private fun drawCircleEq(t: Float, bass: Float, highs: Float) {
        begin()
        val cx = 0f
        val cy = 0f
        for (i in 0 until 128) {
            val a = i * 2f * PI.toFloat() / 128f + t * 0.035f
            val level = smooth[(i * 64 / 128) % 64]
            val inner = 0.34f
            val outer = inner + 0.10f + level * (0.38f + bass * 0.12f)
            line(cx + cos(a) * inner, cy + sin(a) * inner,
                cx + cos(a) * outer, cy + sin(a) * outer)
        }
        flush(GLES20.GL_LINES, 0.16f, 0.88f + highs * 0.12f, 0.52f, 0.86f, 2.0f)
        begin()
        for (i in 0 until 128) {
            val a1 = i * 2f * PI.toFloat() / 128f
            val a2 = (i + 1) * 2f * PI.toFloat() / 128f
            line(cos(a1) * 0.31f, sin(a1) * 0.31f, cos(a2) * 0.31f, sin(a2) * 0.31f)
        }
        flush(GLES20.GL_LINES, 0.25f, 1f, 0.72f, 0.42f, 1.2f)
    }

    private fun drawDancerSpectrum(bass: Float) {
        begin()
        for (i in 0 until 32) {
            val x = -0.94f + i * 0.0605f
            val h = 0.05f + smooth[i] * (0.66f + bass * 0.18f)
            line(x, 0.02f, x, 0.02f + h)
            line(x, -0.02f, x, -0.02f - h)
            val p = peak[i] * 0.78f
            line(x - 0.012f, 0.02f + p, x + 0.012f, 0.02f + p)
            line(x - 0.012f, -0.02f - p, x + 0.012f, -0.02f - p)
        }
        flush(GLES20.GL_LINES, 0.20f, 0.95f, 0.55f, 0.92f, 2.2f)
    }

    private fun drawMagmaFlow(t: Float, bass: Float, mids: Float) {
        begin()
        for (i in 0 until 360) {
            val f = i / 360f
            val band = smooth[i % 64]
            val angle = i * 2.39996f + t * (0.18f + bass * 0.28f)
            val radius = 0.08f + (f * 0.84f) + band * (0.10f + mids * 0.14f)
            val x = cos(angle) * radius
            val y = sin(angle) * radius * 0.76f + sin(t * 0.7f + f * 9f) * 0.08f
            vertex(x, y)
        }
        flush(GLES20.GL_POINTS, 1f, 0.34f + bass * 0.24f, 0.08f, 0.82f, 1f)
        begin()
        for (layer in 0 until 5) {
            for (i in 0 until 100) {
                val x1 = -1f + i * 0.02f
                val x2 = x1 + 0.02f
                val y1 = -0.18f + layer * 0.09f + sin(x1 * 4f + t * (0.45f + layer * 0.08f)) * (0.08f + bass * 0.13f)
                val y2 = -0.18f + layer * 0.09f + sin(x2 * 4f + t * (0.45f + layer * 0.08f)) * (0.08f + bass * 0.13f)
                line(x1, y1, x2, y2)
            }
        }
        flush(GLES20.GL_LINES, 1f, 0.22f + mids * 0.18f, 0.035f, 0.42f, 2.5f)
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
                throw IllegalStateException("Visualizer shader compile failed: $error")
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
            throw IllegalStateException("Visualizer shader link failed: " + GLES20.glGetProgramInfoLog(linked))
        }
        return linked
    }
}
