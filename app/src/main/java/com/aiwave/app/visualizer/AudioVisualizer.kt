package com.aiwave.app.visualizer

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.*

private val Neon = Color(0xFF39F58A)
private val Cyan = Color(0xFF54DFFF)
private val Deep = Color(0xFF050807)

@Composable
fun AudioVisualizer(
    mode: VisualizerMode,
    sessionId: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permissionGranted = it
    }
    var levels by remember { mutableStateOf(FloatArray(64) { 0.015f }) }
    var waveform by remember { mutableStateOf(FloatArray(128) { 0f }) }
    var captureActive by remember { mutableStateOf(false) }
    val engine = remember { VisualizerEngine() }

    LaunchedEffect(Unit) {
        if (!permissionGranted) permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    DisposableEffect(sessionId, permissionGranted) {
        if (permissionGranted && sessionId > 0) {
            captureActive = engine.start(sessionId, object : VisualizerEngine.Listener {
                override fun onAudioData(waveformData: ByteArray?, fft: ByteArray?) {
                    waveformData?.let { raw ->
                        val values = FloatArray(128) { i ->
                            val index = (i * raw.size / 128).coerceIn(0, raw.lastIndex)
                            ((raw[index].toInt() and 0xFF) - 128) / 128f
                        }
                        waveform = values
                    }
                    fft?.let { raw ->
                        val bins = FloatArray(64)
                        for (i in 0 until 64) {
                            val index = 2 + i * 2
                            if (index + 1 < raw.size) {
                                val real = raw[index].toInt()
                                val imaginary = raw[index + 1].toInt()
                                val magnitude = sqrt((real * real + imaginary * imaginary).toFloat())
                                bins[i] = (ln(1f + magnitude) / 5.2f).coerceIn(0.025f, 1f)
                            }
                        }
                        levels = bins
                    }
                }
            })
        } else {
            captureActive = false
        }
        onDispose {
            engine.stop()
            captureActive = false
        }
    }

    // Smooth decay keeps the meter responsive without flicker between FFT frames.
    var smoothed by remember { mutableStateOf(FloatArray(64) { 0.015f }) }
    LaunchedEffect(levels) {
        smoothed = FloatArray(64) { i -> max(levels[i], smoothed[i] * 0.78f) }
        delay(28)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(if (compact) 12.dp else 22.dp))
            .background(Deep),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize().padding(if (compact) 12.dp else 22.dp)) {
            val w = size.width
            val h = size.height
            val center = Offset(w / 2f, h / 2f)
            val barCount = 48
            when (mode) {
                VisualizerMode.OFF -> Unit
                VisualizerMode.DUAL_VU -> {
                    val gap = h * 0.22f
                    repeat(2) { row ->
                        val y = center.y + (row - 0.5f) * gap
                        val value = (smoothed.take(24).average().toFloat() * 1.8f).coerceIn(0.04f, 1f)
                        val xEnd = w * value
                        drawLine(Color(0xFF1B3026), Offset(0f, y), Offset(w, y), 5.dp.toPx(), StrokeCap.Round)
                        drawLine(Neon, Offset(0f, y), Offset(xEnd, y), 5.dp.toPx(), StrokeCap.Round)
                        drawCircle(Cyan, 3.dp.toPx(), Offset(xEnd, y))
                    }
                }
                VisualizerMode.WAVE -> {
                    val path = Path()
                    for (i in waveform.indices) {
                        val x = w * i / (waveform.size - 1f)
                        val y = center.y - waveform[i] * h * 0.43f
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, Neon.copy(alpha = 0.18f), style = androidx.compose.ui.graphics.drawscope.Stroke(12.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(path, Neon, style = androidx.compose.ui.graphics.drawscope.Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
                }
                VisualizerMode.SPECTRUM -> {
                    val gap = w / barCount
                    repeat(barCount) { i ->
                        val value = smoothed[(i * smoothed.size / barCount).coerceIn(0, 63)]
                        val height = (h * value * 0.92f).coerceAtLeast(3.dp.toPx())
                        val x = i * gap + gap * 0.18f
                        val width = gap * 0.64f
                        drawRoundRect(Color(0xFF10251A), Offset(x, h - height), androidx.compose.ui.geometry.Size(width, height), androidx.compose.ui.geometry.CornerRadius(width / 2))
                        drawRoundRect(if (value > 0.72f) Cyan else Neon, Offset(x, h - height), androidx.compose.ui.geometry.Size(width, height), androidx.compose.ui.geometry.CornerRadius(width / 2))
                    }
                }
                VisualizerMode.VINYL -> {
                    val bass = smoothed.take(8).average().toFloat().coerceIn(0f, 1f)
                    val radius = min(w, h) * (0.32f + bass * 0.05f)
                    drawCircle(Color(0xFF111A16), radius, center)
                    repeat(7) { i ->
                        drawCircle(Color(0xFF52645A).copy(alpha = 0.45f), radius * (0.38f + i * 0.085f), center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    }
                    drawCircle(Neon.copy(alpha = 0.85f), radius * (0.12f + bass * 0.04f), center)
                    drawCircle(Color.White, 2.dp.toPx(), center)
                }
                VisualizerMode.PARTICLES -> {
                    repeat(64) { i ->
                        val value = smoothed[i]
                        val angle = i * 2.39996f
                        val radius = (min(w, h) * (0.08f + value * 0.42f))
                        val point = Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius)
                        drawLine(Neon.copy(alpha = 0.18f + value * 0.55f), center, point, (0.5f + value * 1.8f).dp.toPx())
                        drawCircle(if (value > 0.65f) Cyan else Neon, (1.2f + value * 3f).dp.toPx(), point)
                    }
                }
                VisualizerMode.MATRIX -> {
                    val columns = 18
                    repeat(columns) { col ->
                        val value = smoothed[(col * 3).coerceAtMost(63)]
                        val count = (2 + value * 13).toInt()
                        repeat(count) { row ->
                            val x = (col + 0.5f) * w / columns
                            val y = h - (row + 1) * h / 15f
                            drawRoundRect(if (row == count - 1) Cyan else Neon.copy(alpha = 0.18f + 0.7f * (1f - row / 15f)), Offset(x - 2.dp.toPx(), y), androidx.compose.ui.geometry.Size(4.dp.toPx(), 5.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                        }
                    }
                }
            }
        }
        if (!permissionGranted) {
            Text("ALLOW AUDIO ACCESS TO VISUALIZE", color = Neon, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        } else if (sessionId <= 0 || !captureActive) {
            Text("WAITING FOR AUDIO SESSION", color = Color(0xFF718078), fontSize = 9.sp)
        }
    }
}

@Composable
fun VisualModeGlyph(mode: VisualizerMode, selected: Boolean) {
    val color = if (selected) Neon else Color(0xFF8A9B91)
    Canvas(Modifier.size(42.dp)) {
        val w = size.width
        val h = size.height
        when (mode) {
            VisualizerMode.OFF -> drawCircle(color, 3.dp.toPx(), Offset(w / 2, h / 2))
            VisualizerMode.DUAL_VU -> repeat(2) { drawLine(color, Offset(2.dp.toPx(), h * (0.35f + it * 0.3f)), Offset(w * (0.7f + it * 0.12f), h * (0.35f + it * 0.3f)), 3.dp.toPx(), StrokeCap.Round) }
            VisualizerMode.WAVE -> {
                val p = Path()
                for (i in 0..24) {
                    val x = w * i / 24f
                    val y = h / 2 + sin(i * 0.7f) * h * 0.28f
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                drawPath(p, color, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
            VisualizerMode.SPECTRUM -> repeat(9) { i ->
                val bh = (0.2f + abs(sin(i * 0.8f)) * 0.7f) * h
                drawRoundRect(color, Offset(i * w / 9f + 1.dp.toPx(), h - bh), androidx.compose.ui.geometry.Size(2.5.dp.toPx(), bh), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
            }
            VisualizerMode.VINYL -> {
                drawCircle(color, h * 0.43f, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                drawCircle(color, h * 0.2f, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                drawCircle(color, 2.dp.toPx())
            }
            VisualizerMode.PARTICLES -> repeat(8) { i -> drawCircle(color, 2.dp.toPx(), Offset(w / 2 + cos(i * 0.8f) * w * 0.35f, h / 2 + sin(i * 0.8f) * h * 0.35f)) }
            VisualizerMode.MATRIX -> repeat(4) { i -> repeat(3) { j -> drawCircle(color.copy(alpha = 1f - j * 0.25f), 1.7.dp.toPx(), Offset(w * (0.2f + i * 0.2f), h * (0.2f + j * 0.3f))) } }
        }
    }
}
