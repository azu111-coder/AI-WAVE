package com.aiwave.app

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * GPU radial visualizer. Audio arrives from the Media3 PCM tap; this view never
 * requests microphone permission. The GL thread samples only the newest frame.
 */
@Composable
fun OpenGlRadialVisualizer(
    modifier: Modifier,
    sessionId: Int,
    isPlaying: Boolean,
    accentRed: Float,
    accentGreen: Float,
    accentBlue: Float
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val renderer = androidx.compose.runtime.remember(accentRed, accentGreen, accentBlue) {
        RadialGlRenderer(accentRed, accentGreen, accentBlue)
    }
    val view = androidx.compose.runtime.remember(context, renderer) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setPreserveEGLContextOnPause(true)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    DisposableEffect(view, lifecycleOwner, sessionId, isPlaying) {
        val target = renderer
        val subscription = AudioCaptureManager.subscribe(sessionId, AudioCaptureManager.Listener { _, fft ->
            if (fft != null && fft.size >= 128) target?.submit(fft)
        })
        target?.setPlaying(isPlaying)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            subscription?.let(AudioCaptureManager::unsubscribe)
            view.onPause()
        }
    }

    AndroidView(factory = { view }, modifier = modifier, update = { })
}

private class RadialGlRenderer(
    private val red: Float,
    private val green: Float,
    private val blue: Float
) : GLSurfaceView.Renderer {
    // The published spectrum is immutable after publication, so the GL thread can
    // consume the latest PCM frame without allocating or copying another FloatArray.
    private val latest = AtomicReference<ByteArray?>(null)
    private val smooth = FloatArray(64)
    private var lastFrameNanos = 0L
    private val rayCos = FloatArray(128) { i -> cos(-PI / 2.0 + i * (2.0 * PI / 128.0)).toFloat() }
    private val raySin = FloatArray(128) { i -> sin(-PI / 2.0 + i * (2.0 * PI / 128.0)).toFloat() }
    private val circleCos = FloatArray(97) { i -> cos(i * 2.0 * PI / 96.0).toFloat() }
    private val circleSin = FloatArray(97) { i -> sin(i * 2.0 * PI / 96.0).toFloat() }
    @Volatile private var playing = false
    private var program = 0
    private var positionHandle = 0
    private var colorHandle = 0
    private var width = 1
    private var height = 1
    private val vertices = FloatArray(128 * 2 * 12 + 96 * 2 * 12)
    private val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    fun submit(spectrum: ByteArray) { latest.set(spectrum) }
    fun setPlaying(value: Boolean) { playing = value }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        val vertexShader = compile(GLES30.GL_VERTEX_SHADER, """
            #version 300 es
            in vec2 aPosition;
            in vec4 aColor;
            out vec4 vColor;
            void main() { gl_Position = vec4(aPosition, 0.0, 1.0); vColor = aColor; }
        """.trimIndent())
        val fragmentShader = compile(GLES30.GL_FRAGMENT_SHADER, """
            #version 300 es
            precision mediump float;
            in vec4 vColor;
            out vec4 outColor;
            void main() { outColor = vColor; }
        """.trimIndent())
        program = GLES30.glCreateProgram().also {
            GLES30.glAttachShader(it, vertexShader)
            GLES30.glAttachShader(it, fragmentShader)
            GLES30.glLinkProgram(it)
        }
        positionHandle = GLES30.glGetAttribLocation(program, "aPosition")
        colorHandle = GLES30.glGetAttribLocation(program, "aColor")
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        return shader
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.coerceAtLeast(1); height = h.coerceAtLeast(1)
        GLES30.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        if (program == 0) return
        val target = latest.get()
        val now = System.nanoTime()
        val dt = if (lastFrameNanos == 0L) 1f / 60f
                 else ((now - lastFrameNanos) / 1_000_000_000f).coerceIn(1f / 240f, 0.05f)
        lastFrameNanos = now
        val response = if (playing) 1f else 0.16f
        if (target != null) {
            // Time-based attack/release keeps the motion consistent at 60/90 Hz.
            val attack = 1f - kotlin.math.exp(-dt / 0.035f)
            val release = 1f - kotlin.math.exp(-dt / 0.095f)
            for (i in 0 until 64) {
                val desired = ((target[i * 2].toInt() and 0xff) / 88f).coerceIn(0f, 1f) * response
                val speed = if (desired > smooth[i]) attack else release
                smooth[i] += (desired - smooth[i]) * speed
            }
        } else {
            for (i in 0 until 64) smooth[i] *= 0.96f
        }

        val data = vertices
        var p = 0
        // Normalize both axes to the shorter screen side so the radial scene
        // stays circular and does not become oversized on a portrait display.
        val shortSide = minOf(width, height).toFloat()
        val aspectX = shortSide / width.toFloat()
        val aspectY = shortSide / height.toFloat()
        val core = 0.265f
        for (i in 0 until 128) {
            val e = smooth[i * 64 / 128]
            val inner = core * 1.48f
            val length = 0.07f + e * 0.49f
            val x1 = rayCos[i] * inner * aspectX
            val y1 = raySin[i] * inner * aspectY
            val x2 = rayCos[i] * (inner + length) * aspectX
            val y2 = raySin[i] * (inner + length) * aspectY
            // Two layered strokes create a soft halo and a crisp bright ray.
            p = putLine(data, p, x1, y1, x2, y2, red, green, blue, 0.14f + e * 0.20f)
            p = putLine(data, p, x1, y1, x2, y2, red, green, blue, 0.34f + e * 0.64f)
        }
        // Three thin concentric circles around the centre.
        p = putCircle(data, p, core * 1.27f, 0.24f, aspectX, aspectY)
        p = putCircle(data, p, core * (0.94f + smooth[2] * response * 0.12f), 0.78f, aspectX, aspectY)
        buffer.clear()
        buffer.put(data, 0, p)
        buffer.position(0)
        GLES30.glUseProgram(program)
        GLES30.glEnableVertexAttribArray(positionHandle)
        GLES30.glEnableVertexAttribArray(colorHandle)
        buffer.position(0)
        GLES30.glVertexAttribPointer(positionHandle, 2, GLES30.GL_FLOAT, false, 24, buffer)
        buffer.position(2)
        GLES30.glVertexAttribPointer(colorHandle, 4, GLES30.GL_FLOAT, false, 24, buffer)
        GLES30.glLineWidth(2f)
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, p / 6)
        GLES30.glDisableVertexAttribArray(positionHandle)
        GLES30.glDisableVertexAttribArray(colorHandle)
    }

    private fun putLine(a: FloatArray, start: Int, x1: Float, y1: Float, x2: Float, y2: Float,
                        r: Float, g: Float, b: Float, alpha: Float): Int {
        var i = start
        repeat(2) { endpoint ->
            a[i++] = if (endpoint == 0) x1 else x2
            a[i++] = if (endpoint == 0) y1 else y2
            a[i++] = r; a[i++] = g; a[i++] = b; a[i++] = alpha
        }
        return i
    }

    private fun putCircle(
        a: FloatArray, start: Int, radius: Float, alpha: Float,
        aspectX: Float, aspectY: Float
    ): Int {
        var i = start
        var px = circleCos[0] * radius * aspectX
        var py = circleSin[0] * radius * aspectY
        for (n in 1..96) {
            val x = circleCos[n] * radius * aspectX
            val y = circleSin[n] * radius * aspectY
            i = putLine(a, i, px, py, x, y, red, green, blue, alpha)
            px = x; py = y
        }
        return i
    }
}
