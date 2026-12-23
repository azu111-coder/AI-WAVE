package com.aiwave.app.visualizer

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.ln
import kotlin.math.sqrt

@Composable
fun AudioVisualizer(
    mode: VisualizerMode,
    sessionId: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var captureActive by remember { mutableStateOf(false) }
    val glViewRef = remember { AtomicReference<ThreeDVisualizerView?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { permissionGranted = it }

    LaunchedEffect(Unit) {
        if (!permissionGranted) {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(sessionId, permissionGranted) {
        val engine = VisualizerEngine()
        captureActive = if (permissionGranted && sessionId > 0) {
            engine.start(sessionId, object : VisualizerEngine.Listener {
                override fun onAudioData(waveform: ByteArray?, fft: ByteArray?) {
                    if (fft == null || fft.size < 8) return
                    glViewRef.get()?.setAudioLevels(fftToLogBands(fft))
                }
            })
        } else {
            false
        }

        onDispose {
            engine.stop()
            captureActive = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            glViewRef.getAndSet(null)?.onPause()
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF020504)),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                ThreeDVisualizerView(viewContext).also {
                    glViewRef.set(it)
                    it.setScene(mode)
                }
            },
            update = { view ->
                glViewRef.set(view)
                view.setScene(mode)
            }
        )

        if (!permissionGranted) {
            Text(
                "ALLOW AUDIO ACCESS TO VISUALIZE",
                color = Color(0xFF39F58A),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        } else if (sessionId <= 0 || !captureActive) {
            Text(
                "WAITING FOR AUDIO SESSION",
                color = Color(0xFF718078),
                fontSize = 9.sp
            )
        }
    }
}

/**
 * Converts Android Visualizer's signed FFT byte pairs into 64 logarithmic
 * frequency bands. The low bins are kept separate for bass detail while
 * the upper spectrum is compressed logarithmically.
 */
private fun fftToLogBands(fft: ByteArray): FloatArray {
    val complexBins = (fft.size / 2).coerceAtLeast(2)
    val output = FloatArray(64)
    val maxBin = (complexBins - 1).coerceAtLeast(2)

    for (band in output.indices) {
        val start = (1.0 * Math.pow(maxBin.toDouble(), band / 64.0))
            .toInt().coerceIn(1, maxBin - 1)
        val end = (1.0 * Math.pow(maxBin.toDouble(), (band + 1) / 64.0))
            .toInt().coerceIn(start + 1, maxBin)

        var sum = 0.0
        var count = 0
        for (bin in start until end) {
            val offset = bin * 2
            if (offset + 1 >= fft.size) break
            val real = fft[offset].toInt()
            val imaginary = fft[offset + 1].toInt()
            sum += sqrt((real * real + imaginary * imaginary).toDouble())
            count++
        }

        val magnitude = if (count > 0) sum / count else 0.0
        // Log compression keeps quieter details visible without flattening transients.
        output[band] = (ln(1.0 + magnitude) / ln(181.0))
            .toFloat().coerceIn(0.015f, 1f)
    }
    return output
}

@Composable
fun VisualModeGlyph(mode: VisualizerMode, selected: Boolean) {
    val color = if (selected) Color(0xFF39F58A) else Color(0xFF8A9B91)
    androidx.compose.foundation.Canvas(Modifier.size(42.dp)) {
        val w = size.width
        val h = size.height
        val center = androidx.compose.ui.geometry.Offset(w / 2f, h / 2f)
        when (mode) {
            VisualizerMode.OFF -> drawCircle(color, 3f, center)
            VisualizerMode.TUNNEL_3D -> {
                repeat(4) { i ->
                    drawCircle(
                        color.copy(alpha = 1f - i * 0.18f),
                        h * (0.12f + i * 0.09f),
                        center,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f)
                    )
                }
            }
            VisualizerMode.GALAXY_3D, VisualizerMode.PARTICLES -> repeat(12) { i ->
                val a = i * 0.5236f
                drawCircle(
                    color,
                    2.2f,
                    androidx.compose.ui.geometry.Offset(
                        center.x + kotlin.math.cos(a) * w * 0.32f,
                        center.y + kotlin.math.sin(a) * h * 0.32f
                    )
                )
            }
            VisualizerMode.ORBITAL_3D, VisualizerMode.VINYL -> {
                drawCircle(color, h * 0.38f, center, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
                drawOval(
                    color,
                    androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.37f),
                    androidx.compose.ui.geometry.Size(w * 0.64f, h * 0.26f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5f)
                )
            }
            VisualizerMode.LIQUID_3D, VisualizerMode.WAVE -> {
                val path = androidx.compose.ui.graphics.Path()
                for (i in 0..24) {
                    val x = w * i / 24f
                    val y = center.y + kotlin.math.sin(i * 0.65f) * h * 0.25f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            }
            VisualizerMode.DIGITAL_WORLD, VisualizerMode.MATRIX -> {
                repeat(5) { i ->
                    drawLine(
                        color.copy(alpha = 0.7f),
                        androidx.compose.ui.geometry.Offset(w * i / 5f, h * 0.18f),
                        androidx.compose.ui.geometry.Offset(w * i / 5f, h * 0.82f),
                        1.5f
                    )
                    drawLine(
                        color.copy(alpha = 0.7f),
                        androidx.compose.ui.geometry.Offset(w * 0.1f, h * i / 5f),
                        androidx.compose.ui.geometry.Offset(w * 0.9f, h * i / 5f),
                        1.5f
                    )
                }
            }
            VisualizerMode.DUAL_VU, VisualizerMode.SPECTRUM -> repeat(9) { i ->
                val barHeight = (0.2f + kotlin.math.abs(kotlin.math.sin(i * 0.8f)) * 0.7f) * h
                drawLine(
                    color,
                    androidx.compose.ui.geometry.Offset(i * w / 9f + 2f, h),
                    androidx.compose.ui.geometry.Offset(i * w / 9f + 2f, h - barHeight),
                    2.5f
                )
            }
        }
    }
}
