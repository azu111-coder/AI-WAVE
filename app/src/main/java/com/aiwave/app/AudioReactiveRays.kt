package com.aiwave.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.math.cos
import kotlin.math.sin

/**
 * A compact radial spectrum around the iWΛY core, driven by PCM from the playing track.
 * No microphone or Android RECORD_AUDIO permission is used.
 */
@Composable
fun AudioReactiveRays(
    modifier: Modifier = Modifier,
    sessionId: Int,
    isPlaying: Boolean
) {
    val accent = LocalPlayerDesign.current.accent
    var bands by remember { mutableStateOf(FloatArray(64)) }
    val lastFrameNanos = remember { AtomicLong(0L) }

    DisposableEffect(sessionId) {
        val subscription = AudioCaptureManager.subscribe(
            sessionId,
            AudioCaptureManager.Listener { _, fft ->
                if (fft != null && fft.size >= 128) {
                    val now = System.nanoTime()
                    if (now - lastFrameNanos.get() >= 28_000_000L) {
                        lastFrameNanos.set(now)
                        val next = FloatArray(64) { index ->
                            val real = fft[index * 2].toInt().toDouble()
                            val imaginary = fft[index * 2 + 1].toInt().toDouble()
                            val magnitude = sqrt(real * real + imaginary * imaginary)
                            (ln(1.0 + magnitude) / ln(34.0)).toFloat().coerceIn(0f, 1f)
                        }
                        bands = next
                    }
                }
            }
        )
        onDispose { subscription?.let(AudioCaptureManager::unsubscribe) }
    }

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val dimension = size.minDimension
        val coreRadius = dimension * 0.155f
        val innerRadius = dimension * 0.235f
        val rayCount = 96

        drawCircle(accent.copy(alpha = 0.055f), radius = coreRadius * 1.9f, center = center)
        drawCircle(
            accent.copy(alpha = 0.24f),
            radius = coreRadius * 1.34f,
            center = center,
            style = Stroke(width = 1.1.dp.toPx())
        )

        for (i in 0 until rayCount) {
            val angle = -PI.toFloat() / 2f + i * (2f * PI.toFloat() / rayCount)
            val bandIndex = (i * 64 / rayCount).coerceIn(0, 63)
            val energy = if (isPlaying) bands[bandIndex] else 0f
            val length = dimension * (0.025f + energy * 0.205f)
            val start = Offset(
                center.x + cos(angle) * innerRadius,
                center.y + sin(angle) * innerRadius
            )
            val end = Offset(
                center.x + cos(angle) * (innerRadius + length),
                center.y + sin(angle) * (innerRadius + length)
            )
            drawLine(
                color = accent.copy(alpha = 0.22f + energy * 0.72f),
                start = start,
                end = end,
                strokeWidth = (1.0f + energy * 2.0f).dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        drawCircle(
            accent.copy(alpha = if (isPlaying) 0.52f else 0.28f),
            radius = coreRadius,
            center = center,
            style = Stroke(width = 1.4.dp.toPx())
        )
    }
}
