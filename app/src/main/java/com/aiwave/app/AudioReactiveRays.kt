package com.aiwave.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class VisualizerStyle(val id: String, val title: String, val subtitle: String) {
    RADIAL("RADIAL", "RADIAL", "Лучевой спектр"),
    PARTICLES("PARTICLES", "PARTICLES", "Энергетические частицы"),
    ORBIT("ORBIT", "ORBIT", "Пульсирующие орбиты"),
    WAVEFORM("WAVEFORM", "WAVEFORM", "Круговая звуковая волна"),
    SPECTRUM("SPECTRUM", "SPECTRUM", "Объёмный спектр");

    companion object {
        fun fromId(id: String?): VisualizerStyle = entries.firstOrNull { it.id == id } ?: RADIAL
    }
}

/** Five independent PCM-driven visual scenes. No microphone is used. */
@Composable
fun AudioReactiveRays(
    modifier: Modifier = Modifier,
    sessionId: Int,
    isPlaying: Boolean,
    style: VisualizerStyle = VisualizerStyle.RADIAL
) {
    val accent = LocalPlayerDesign.current.accent
    if (style == VisualizerStyle.RADIAL) {
        OpenGlRadialVisualizer(
            modifier = modifier,
            sessionId = sessionId,
            isPlaying = isPlaying,
            accentRed = accent.red,
            accentGreen = accent.green,
            accentBlue = accent.blue
        )
        return
    }
    var bands by remember { mutableStateOf(FloatArray(64)) }
    var waveform by remember { mutableStateOf(FloatArray(256)) }

    DisposableEffect(sessionId) {
        val subscription = AudioCaptureManager.subscribe(sessionId, AudioCaptureManager.Listener { wave, fft ->
            if (fft != null && fft.size >= 128) {
                bands = FloatArray(64) { index ->
                    val real = fft[index * 2].toInt().toDouble()
                    val imaginary = fft[index * 2 + 1].toInt().toDouble()
                    val magnitude = sqrt(real * real + imaginary * imaginary)
                    val scaled = magnitude / 26.0
                    val raw = (scaled / (1.0 + scaled)).toFloat()
                    (bands[index] * 0.58f + raw * 0.42f).coerceIn(0f, 1f)
                }
            }
            if (wave != null && wave.size >= 256) waveform = FloatArray(256) { wave[it].toInt() / 128f }
        })
        onDispose { subscription?.let(AudioCaptureManager::unsubscribe) }
    }

    val transition = rememberInfiniteTransition(label = "iway-motion")
    val phase by transition.animateFloat(
        0f, (PI * 2.0).toFloat(),
        infiniteRepeatable(tween(7200, easing = LinearEasing), RepeatMode.Restart),
        label = "visual-phase"
    )

    Canvas(modifier) {
        val d = size.minDimension
        if (d <= 0f) return@Canvas
        val c = Offset(size.width / 2f, size.height / 2f)
        val active = if (isPlaying) 1f else 0.16f
        val core = d * 0.135f

        when (style) {
            VisualizerStyle.RADIAL -> {
                drawCircle(accent.copy(alpha = 0.035f), core * 2.45f, c)
                drawCircle(accent.copy(alpha = 0.075f), core * 1.75f, c)
                val count = 128
                for (i in 0 until count) {
                    val a = -PI.toFloat() / 2f + i * (2f * PI.toFloat() / count)
                    val e = bands[i * 64 / count] * active
                    val inner = core * 1.48f
                    val len = d * (0.035f + e * 0.245f + e * (0.5f + 0.5f * sin(phase * 2f + i * 0.17f)) * 0.035f)
                    val p1 = Offset(c.x + cos(a) * inner, c.y + sin(a) * inner)
                    val p2 = Offset(c.x + cos(a) * (inner + len), c.y + sin(a) * (inner + len))
                    drawLine(accent.copy(alpha = 0.12f + e * 0.20f), p1, p2, (5.5f + e * 5f).dp.toPx(), StrokeCap.Round)
                    drawLine(accent.copy(alpha = 0.30f + e * 0.68f), p1, p2, (0.8f + e * 1.65f).dp.toPx(), StrokeCap.Round)
                }
                drawCircle(accent.copy(alpha = 0.22f), core * 1.27f, c, style = Stroke(1.2.dp.toPx()))
                drawCircle(accent.copy(alpha = 0.72f), core * (0.94f + bands[2] * active * 0.12f), c, style = Stroke(1.6.dp.toPx()))
            }

            VisualizerStyle.PARTICLES -> {
                drawCircle(accent.copy(alpha = 0.045f), d * 0.40f, c)
                val count = 116
                for (i in 0 until count) {
                    val a = i * (2f * PI.toFloat() / count) + phase * (0.12f + (i % 7) * 0.012f)
                    val e = bands[i * 64 / count] * active
                    val orbit = d * (0.19f + (i % 5) * 0.035f)
                    val drift = sin(phase * 1.7f + i * 1.91f) * d * 0.025f
                    val r = (orbit + drift + e * d * 0.10f).coerceIn(d * 0.14f, d * 0.46f)
                    val p = Offset(c.x + cos(a) * r, c.y + sin(a) * r)
                    val dot = (1.0f + e * 3.2f + (i % 3) * 0.35f).dp.toPx()
                    drawCircle(accent.copy(alpha = 0.10f + e * 0.16f), dot * 3.8f, p)
                    drawCircle(accent.copy(alpha = 0.35f + e * 0.60f), dot, p)
                }
                drawCircle(accent.copy(alpha = 0.12f), core * 1.65f, c)
                drawCircle(accent.copy(alpha = 0.58f), core * (0.92f + bands[1] * active * 0.15f), c, style = Stroke(2.dp.toPx()))
                drawCircle(accent.copy(alpha = 0.16f), core * 0.68f, c)
            }

            VisualizerStyle.ORBIT -> {
                val ringRadii = floatArrayOf(0.205f, 0.295f, 0.385f)
                for (ring in ringRadii.indices) {
                    val radius = d * ringRadii[ring]
                    val e = bands[ring * 8 + 4] * active
                    drawCircle(accent.copy(alpha = 0.10f + e * 0.10f), radius, c, style = Stroke((1.0f + e * 1.2f).dp.toPx()))
                    val nodes = 3 + ring * 2
                    for (node in 0 until nodes) {
                        val direction = if (ring % 2 == 0) 1f else -1f
                        val a = phase * (0.28f + ring * 0.13f) * direction + node * (2f * PI.toFloat() / nodes) + ring * 0.8f
                        val ne = bands[(node * 7 + ring * 13) % 64] * active
                        val r = radius + ne * d * 0.035f
                        val p = Offset(c.x + cos(a) * r, c.y + sin(a) * r)
                        val dot = (3.0f + ne * 5f).dp.toPx()
                        drawCircle(accent.copy(alpha = 0.12f + ne * 0.18f), dot * 3.2f, p)
                        drawCircle(accent.copy(alpha = 0.55f + ne * 0.42f), dot, p)
                    }
                }
                drawCircle(accent.copy(alpha = 0.055f), core * 1.5f, c)
                drawCircle(accent.copy(alpha = 0.72f), core * (0.94f + bands[3] * active * 0.16f), c, style = Stroke(1.8.dp.toPx()))
                drawCircle(accent.copy(alpha = 0.20f), core * 0.58f, c)
            }

            VisualizerStyle.WAVEFORM -> {
                val count = 256
                val inner = d * 0.205f
                val path = Path()
                for (i in 0 until count) {
                    val a = -PI.toFloat() / 2f + i * (2f * PI.toFloat() / count)
                    val signal = abs(waveform[i]) * active
                    val e = bands[i * 64 / count] * active
                    val r = inner + d * (0.055f * signal + 0.105f * e)
                    val p = Offset(c.x + cos(a) * r, c.y + sin(a) * r)
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
                drawPath(path, accent.copy(alpha = 0.14f), style = Stroke(13.dp.toPx(), cap = StrokeCap.Round))
                drawPath(path, accent.copy(alpha = 0.92f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(accent.copy(alpha = 0.055f), inner * 0.82f, c)
                drawCircle(accent.copy(alpha = 0.38f), inner * 0.70f, c, style = Stroke(1.2.dp.toPx()))
            }

            VisualizerStyle.SPECTRUM -> {
                val count = 48
                val gap = d * 0.006f
                val total = d * 0.76f
                val barWidth = (total - gap * (count - 1)) / count
                val left = c.x - total / 2f
                for (i in 0 until count) {
                    val index = i * 64 / count
                    val e = (bands[index] * 0.72f + bands[63 - index] * 0.28f) * active
                    val h = d * (0.035f + e * 0.31f)
                    val x = left + i * (barWidth + gap) + barWidth / 2f
                    drawLine(accent.copy(alpha = 0.12f + e * 0.15f), Offset(x, c.y - h), Offset(x, c.y + h), barWidth * 2.4f, StrokeCap.Round)
                    drawLine(accent.copy(alpha = 0.34f + e * 0.62f), Offset(x, c.y - h), Offset(x, c.y + h), barWidth.coerceAtLeast(1.5f), StrokeCap.Round)
                }
                drawLine(accent.copy(alpha = 0.18f), Offset(left, c.y), Offset(left + total, c.y), 1.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}
