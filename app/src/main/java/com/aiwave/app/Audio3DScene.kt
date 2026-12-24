package com.aiwave.app

import android.content.Context
import com.aiwave.app.visualizer.AudioCaptureManager
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Minimal real-time OpenGL ES 2.0 iWΛY identity scene.
 * A dimensional audio-reactive core replaces the old headphone silhouette.
 */
@Composable
fun Audio3DScene(
    modifier: Modifier = Modifier,
    audioSessionId: Int,
    isPlaying: Boolean
) {
    val accent = androidx.compose.ui.graphics.Color(LocalPlayerDesign.current.accentColor)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                IdentityGLView(context).apply {
                    setAudioSession(audioSessionId)
                    setPlayback(isPlaying)
                    setAccentColor(accent.red, accent.green, accent.blue)
                }
            },
            update = { view ->
                view.setAudioSession(audioSessionId)
                view.setPlayback(isPlaying)
                view.setAccentColor(accent.red, accent.green, accent.blue)
            }
        )
        Text(
            text = "iWΛY",
            color = accent,
            fontSize = 34.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 3.sp
        )
    }
}

private class IdentityGLView(context: Context) : GLSurfaceView(context) {
    private val scene = IdentityRenderer()
    @Volatile private var currentSessionId = 0
    init {
        setEGLContextClientVersion(2)
        setRenderer(scene)
        renderMode = RENDERMODE_CONTINUOUSLY
        setZOrderOnTop(false)
    }
    fun setAudioSession(id: Int) {
        if (id <= 0 || id == currentSessionId) return
        currentSessionId = id
        queueEvent { scene.attachAudio(id) }
    }
    fun setPlayback(playing: Boolean) { scene.playing = playing }
    fun setAccentColor(r: Float, g: Float, b: Float) {
        queueEvent { scene.setAccentColor(r, g, b) }
    }
    override fun onPause() { queueEvent { scene.releaseAudio() }; super.onPause() }
    override fun onResume() {
        super.onResume()
        if (currentSessionId > 0) queueEvent { scene.attachAudio(currentSessionId) }
    }
}

private class IdentityRenderer : GLSurfaceView.Renderer {
    @Volatile var playing = false
    @Volatile private var bass = 0f
    @Volatile private var treble = 0f
    @Volatile private var accentR = 0.92f
    @Volatile private var accentG = 0.96f
    @Volatile private var accentB = 0.98f
    private var audioSubscription: Long? = null
    private var visualizerSessionId = 0
    private var program = 0
    private var mvp = FloatArray(16)
    private var view = FloatArray(16)
    private var projection = FloatArray(16)
    private var angle = 0f
    private lateinit var core: Mesh
    private lateinit var halo: Mesh
    private lateinit var rays: Mesh
    private lateinit var particles: FloatBuffer
    private var particleCount = 160

    fun setAccentColor(r: Float, g: Float, b: Float) {
        accentR = r.coerceIn(0f, 1f)
        accentG = g.coerceIn(0f, 1f)
        accentB = b.coerceIn(0f, 1f)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.008f, 0.014f, 0.018f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        program = createProgram(VERTEX, FRAGMENT)
        // A true spherical core: equal X/Y/Z radii avoid the flattened look.
        core = sphereMesh(0.84f, 0.84f, 0.84f, 56, 48)
        halo = ringMesh()
        rays = radialRaysMesh(96)
        val p = FloatArray(particleCount * 3)
        for (i in 0 until particleCount) {
            val a = i * 2.39996f
            val radius = 1.15f + (i % 9) * 0.13f
            p[i * 3] = cos(a) * radius
            p[i * 3 + 1] = sin(a) * radius * 1.25f
            p[i * 3 + 2] = -0.5f - (i % 7) * 0.22f
        }
        particles = floatBuffer(p)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        Matrix.perspectiveM(projection, 0, 42f, width.toFloat() / height.coerceAtLeast(1), 0.1f, 20f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        angle += if (playing) 0.0025f + treble * 0.001f else 0.0007f
        Matrix.setLookAtM(view, 0, 0f, 0f, 5.3f, 0f, 0f, 0f, 0f, 1f, 0f)
        GLES20.glUseProgram(program)
        // Until the safe PCM tap is reconnected, keep the scene visibly alive
        // while music plays. Real spectrum values take priority when available.
        val fallbackBeat = if (playing) ((sin(angle * 7.5f) + sin(angle * 12.2f) * 0.32f + 1.32f) / 2.64f).coerceIn(0f, 1f) else 0f
        val energy = maxOf((bass * 0.65f + treble * 0.35f).coerceIn(0f, 1f), fallbackBeat * 0.72f)
        // Radial light rays burst outward from the central iWΛY core.
        drawMesh(rays, 0f, 0f, -0.48f, 1f + energy * 0.20f, -angle * 0.35f, accentR, accentG, accentB, 0.72f + energy * 1.55f)
        drawMesh(halo, 0f, 0f, -0.75f, 1.48f + energy * 0.28f, angle * 0.28f, accentR * 0.55f, accentG * 0.72f, accentB, 0.95f + energy * 0.75f)
        drawMesh(halo, 0f, 0f, -0.82f, 1.18f + energy * 0.22f, -angle * 0.42f, accentR * 0.42f, accentG * 0.52f, accentB * 0.78f, 0.72f + energy * 0.65f)
        drawMesh(core, 0f, 0f, 0.05f, 1.02f + energy * 0.15f, angle * 18f, accentR * 0.18f, accentG * 0.24f, accentB * 0.30f, 1.25f + energy * 1.25f)
        drawParticles(energy)
    }

    private fun drawMesh(mesh: Mesh, x: Float, y: Float, z: Float, scale: Float, rotation: Float, r: Float, g: Float, b: Float, glow: Float) {
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, y, z)
        Matrix.rotateM(model, 0, rotation, 0f, 1f, 0f)
        Matrix.scaleM(model, 0, scale, scale, scale)
        val mv = FloatArray(16)
        Matrix.multiplyMM(mv, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, mv, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uColor"), r, g, b, 1f)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uLight"), -0.45f + sin(angle) * 0.25f, 0.75f, 1f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uGlow"), glow)
        mesh.draw(program)
    }

    private fun drawParticles(energy: Float) {
        val model = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, angle * 12f, 0f, 0f, 1f)
        val mv = FloatArray(16)
        Matrix.multiplyMM(mv, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, mv, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "uMVP"), 1, false, mvp, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(program, "uColor"), accentR, accentG, accentB, 0.72f)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(program, "uLight"), 0f, 0f, 1f)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uGlow"), 0.8f + energy)
        val pos = GLES20.glGetAttribLocation(program, "aPosition")
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 0, particles)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, particleCount)
        GLES20.glDisableVertexAttribArray(pos)
    }

    fun attachAudio(sessionId: Int) {
        if (sessionId <= 0 || (sessionId == visualizerSessionId && audioSubscription != null)) return
        releaseAudio()
        audioSubscription = AudioCaptureManager.subscribe(
            sessionId,
            AudioCaptureManager.Listener { waveform, fft ->
                if (waveform != null && waveform.isNotEmpty()) {
                    var sum = 0f
                    for (sample in waveform) {
                        val n = (sample.toInt() + 128) / 255f
                        sum += n * n
                    }
                    bass = (kotlin.math.sqrt(sum / waveform.size) * 2.8f).coerceIn(0f, 1f)
                }
                if (fft != null && fft.size > 16) {
                    var low = 0f
                    var high = 0f
                    for (i in 2..12 step 2) low += kotlin.math.abs(fft[i].toInt()).toFloat()
                    for (i in 24 until minOf(fft.size, 100) step 2) high += kotlin.math.abs(fft[i].toInt()).toFloat()
                    bass = (low / 700f).coerceIn(0f, 1f)
                    treble = (high / 1800f).coerceIn(0f, 1f)
                }
            }
        )
        visualizerSessionId = if (audioSubscription != null) sessionId else 0
    }

    fun releaseAudio() {
        audioSubscription?.let(AudioCaptureManager::unsubscribe)
        audioSubscription = null
        visualizerSessionId = 0
    }

    private fun createProgram(vertex: String, fragment: String): Int {
        fun shader(type: Int, source: String): Int {
            val id = GLES20.glCreateShader(type)
            GLES20.glShaderSource(id, source); GLES20.glCompileShader(id)
            return id
        }
        val vs = shader(GLES20.GL_VERTEX_SHADER, vertex)
        val fs = shader(GLES20.GL_FRAGMENT_SHADER, fragment)
        return GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vs); GLES20.glAttachShader(it, fs); GLES20.glLinkProgram(it)
        }
    }

    private fun sphereMesh(rx: Float, ry: Float, rz: Float, rings: Int, sectors: Int): Mesh {
        val v = ArrayList<Float>(); val idx = ArrayList<Short>()
        for (r in 0..rings) {
            val phi = PI * r / rings
            for (s in 0..sectors) {
                val theta = 2.0 * PI * s / sectors
                v.add((rx * sin(phi) * cos(theta)).toFloat())
                v.add((ry * cos(phi)).toFloat())
                v.add((rz * sin(phi) * sin(theta)).toFloat())
            }
        }
        for (r in 0 until rings) for (s in 0 until sectors) {
            val a = (r * (sectors + 1) + s).toShort(); val b = (a + sectors + 1).toShort()
            idx.add(a); idx.add(b); idx.add((a + 1).toShort()); idx.add((a + 1).toShort()); idx.add(b); idx.add((b + 1).toShort())
        }
        return Mesh(v.toFloatArray(), idx.toShortArray())
    }

    private fun tubeMesh(): Mesh {
        val v = ArrayList<Float>(); val idx = ArrayList<Short>()
        val steps = 48; val sides = 10
        for (i in 0..steps) {
            val t = PI * i / steps
            val x = (-0.77 + 1.54 * i / steps).toFloat()
            val y = (0.25 + 0.92 * sin(t)).toFloat()
            for (j in 0..sides) {
                val a = 2.0 * PI * j / sides
                v.add((x + 0.105 * cos(a)).toFloat())
                v.add((y + 0.105 * sin(a) * sin(t)).toFloat())
                v.add((0.105 * sin(a) * cos(t)).toFloat())
            }
        }
        for (i in 0 until steps) for (j in 0 until sides) {
            val a = (i * (sides + 1) + j).toShort(); val b = (a + sides + 1).toShort()
            idx.add(a); idx.add((a + 1).toShort()); idx.add(b); idx.add((a + 1).toShort()); idx.add((b + 1).toShort()); idx.add(b)
        }
        return Mesh(v.toFloatArray(), idx.toShortArray())
    }

    private fun radialRaysMesh(count: Int): Mesh {
        val vertices = ArrayList<Float>()
        val indices = ArrayList<Short>()
        for (i in 0 until count) {
            val a = 2.0 * PI * i / count
            val inner = 0.98 + (i % 5) * 0.018
            val outer = 1.38 + (i % 7) * 0.055
            val first = (vertices.size / 3).toShort()
            vertices.add((inner * cos(a)).toFloat()); vertices.add((inner * sin(a)).toFloat()); vertices.add(-0.42f)
            vertices.add((outer * cos(a)).toFloat()); vertices.add((outer * sin(a)).toFloat()); vertices.add(-0.42f)
            indices.add(first); indices.add((first + 1).toShort())
        }
        return Mesh(vertices.toFloatArray(), indices.toShortArray(), GLES20.GL_LINES)
    }

    private fun ringMesh(): Mesh {
        val v = ArrayList<Float>(); val idx = ArrayList<Short>()
        val n = 100
        for (i in 0..n) {
            val a = 2.0 * PI * i / n
            v.add((1.45 * cos(a)).toFloat()); v.add((1.45 * sin(a)).toFloat()); v.add(-0.2f)
        }
        for (i in 0 until n) { idx.add(i.toShort()); idx.add((i + 1).toShort()) }
        return Mesh(v.toFloatArray(), idx.toShortArray(), GLES20.GL_LINES)
    }

    companion object {
        private const val VERTEX = "attribute vec4 aPosition; uniform mat4 uMVP; uniform vec4 uColor; uniform vec3 uLight; uniform float uGlow; varying vec4 vColor; void main(){ vec3 n=normalize(aPosition.xyz); float d=max(dot(n,normalize(uLight)),0.0); float rim=pow(1.0-max(dot(n,vec3(0.0,0.0,1.0)),0.0),2.0); float light=0.28+d*0.62+rim*0.35+uGlow*0.16; vColor=vec4(uColor.rgb*light,uColor.a); gl_Position=uMVP*aPosition; gl_PointSize=2.0+uGlow*2.5; }"
        private const val FRAGMENT = "precision mediump float; varying vec4 vColor; void main(){ gl_FragColor=vColor; }"
    }
}

private class Mesh(vertices: FloatArray, indices: ShortArray, private val mode: Int = GLES20.GL_TRIANGLES) {
    private val vertexBuffer: FloatBuffer = floatBuffer(vertices)
    private val indexBuffer: ShortBuffer = ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer().apply { put(indices); position(0) }
    private val count = indices.size
    fun draw(program: Int) {
        val position = GLES20.glGetAttribLocation(program, "aPosition")
        GLES20.glEnableVertexAttribArray(position)
        GLES20.glVertexAttribPointer(position, 3, GLES20.GL_FLOAT, false, 0, vertexBuffer)
        if (mode == GLES20.GL_LINES) GLES20.glDrawElements(mode, count, GLES20.GL_UNSIGNED_SHORT, indexBuffer)
        else GLES20.glDrawElements(mode, count, GLES20.GL_UNSIGNED_SHORT, indexBuffer)
        GLES20.glDisableVertexAttribArray(position)
        vertexBuffer.position(0); indexBuffer.position(0)
    }
}

private fun floatBuffer(values: FloatArray): FloatBuffer =
    ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(values); position(0) }
