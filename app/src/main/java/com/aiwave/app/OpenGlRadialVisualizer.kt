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
            if (fft != null && fft.size >= 128) {
                val values = FloatArray(64) { i -> (fft[i * 2].toInt() and 0xff) / 88f }
                target?.submit(values)
            }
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
    private val latest = AtomicReference(FloatArray(64))
    private val smooth = FloatArray(64)
    @Volatile private var playing = false
    private var program = 0
    private var positionHandle = 0
    private var colorHandle = 0
    private var vertexBuffer: FloatBuffer? = null
    private var width = 1
    private var height = 1
    private val vertices = FloatArray(128 * 2 * 12 + 96 * 2 * 12)
    private val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    fun submit(values: FloatArray) { latest.set(values) }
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
        val response = if (playing) 1f else 0.16f
        for (i in 0 until 64) {
            val desired = target[i].coerceIn(0f, 1f) * response
            val speed = if (desired > smooth[i]) 0.42f else 0.16f
            smooth[i] += (desired - smooth[i]) * speed
        }

        val data = vertices
        var p = 0
        val aspectX = height.toFloat() / width.toFloat()
        val aspectY = 1f
        val core = 0.265f
        for (i in 0 until 128) {
            val angle = -PI / 2.0 + i * (2.0 * PI / 128.0)
            val e = smooth[i * 64 / 128]
            val inner = core * 1.48f
            val length = 0.07f + e * 0.49f
            val x1 = cos(angle).toFloat() * inner * aspectX
            val y1 = sin(angle).toFloat() * inner * aspectY
            val x2 = cos(angle).toFloat() * (inner + length) * aspectX
            val y2 = sin(angle).toFloat() * (inner + length) * aspectY
            // Two layered strokes create a soft halo and a crisp bright ray.
            p = putLine(data, p, x1, y1, x2, y2, red, green, blue, 0.14f + e * 0.20f)
            p = putLine(data, p, x1, y1, x2, y2, red, green, blue, 0.34f + e * 0.64f)
        }
        // Three thin concentric circles around the centre.
        p = putCircle(data, p, core * 1.27f, 0.24f, aspectX)
        p = putCircle(data, p, core * (0.94f + smooth[2] * response * 0.12f), 0.78f, aspectX)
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

    private fun putCircle(a: FloatArray, start: Int, radius: Float, alpha: Float, aspectX: Float): Int {
        var i = start
        var px = cos(0.0).toFloat() * radius * aspectX
        var py = sin(0.0).toFloat() * radius
        for (n in 1..96) {
            val angle = n * 2.0 * PI / 96.0
            val x = cos(angle).toFloat() * radius * aspectX
            val y = sin(angle).toFloat() * radius
            i = putLine(a, i, px, py, x, y, red, green, blue, alpha)
            px = x; py = y
        }
        return i
    }
}
