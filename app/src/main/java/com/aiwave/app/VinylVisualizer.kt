package com.aiwave.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Constant-speed vinyl rotation. The record pauses at its current angle with playback. */
@Composable
fun VinylVisualizer(
    modifier: Modifier = Modifier,
    isPlaying: Boolean
) {
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                rotation.animateTo(
                    targetValue = rotation.value + 360f,
                    animationSpec = tween(durationMillis = 5200, easing = LinearEasing)
                )
            }
        }
    }

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val discSize = minOf(maxWidth, maxHeight) * 0.78f
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // The platter and printed label rotate together.
            Box(
                modifier = Modifier.size(discSize).graphicsLayer { rotationZ = rotation.value },
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f
                    val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF55585D), Color(0xFF292C31),
                                Color(0xFF111317), Color(0xFF030405)
                            ),
                            center = androidx.compose.ui.geometry.Offset(
                                center.x - radius * 0.20f, center.y - radius * 0.24f
                            ),
                            radius = radius * 1.18f
                        ),
                        radius = radius * 0.985f,
                        center = center
                    )
                    // Clearly defined outer rim and inner platter boundary.
                    drawCircle(Color(0xFFBFC3C9).copy(alpha = 0.58f), radius * 0.972f, center, style = Stroke(radius * 0.012f))
                    drawCircle(Color.Black.copy(alpha = 0.9f), radius * 0.925f, center, style = Stroke(radius * 0.020f))
                    drawCircle(Color(0xFF9DA2AA).copy(alpha = 0.30f), radius * 0.445f, center, style = Stroke(radius * 0.008f))

                    // Fine grooves with alternating highlights for a more visible vinyl texture.
                    for (i in 0 until 27) {
                        val grooveRadius = radius * (0.47f + i * 0.0168f)
                        val alpha = if (i % 2 == 0) 0.30f else 0.13f
                        drawCircle(
                            color = Color(0xFFD8DCE2).copy(alpha = alpha),
                            radius = grooveRadius,
                            center = center,
                            style = Stroke(width = radius * 0.0038f)
                        )
                    }

                    // Two soft reflections catch the grooves as the record turns.
                    drawArc(
                        color = Color.White.copy(alpha = 0.18f),
                        startAngle = 205f, sweepAngle = 58f, useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(center.x - radius * 0.82f, center.y - radius * 0.82f),
                        size = androidx.compose.ui.geometry.Size(radius * 1.64f, radius * 1.64f),
                        style = Stroke(width = radius * 0.085f)
                    )
                    drawArc(
                        color = Color(0xFFBFC7D2).copy(alpha = 0.10f),
                        startAngle = 25f, sweepAngle = 42f, useCenter = false,
                        topLeft = androidx.compose.ui.geometry.Offset(center.x - radius * 0.76f, center.y - radius * 0.76f),
                        size = androidx.compose.ui.geometry.Size(radius * 1.52f, radius * 1.52f),
                        style = Stroke(width = radius * 0.035f)
                    )
                }

                // Centre label, fixed to the rotating record.
                Box(
                    modifier = Modifier.fillMaxSize(0.39f).clip(CircleShape).background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF6B5140), Color(0xFF30251F), Color(0xFF100D0B))
                        )
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(Color(0xFFE0BD82), style = Stroke(width = 1.5.dp.toPx()))
                        drawCircle(
                            Color.White.copy(alpha = 0.20f),
                            radius = size.minDimension * 0.39f,
                            style = Stroke(width = 0.8.dp.toPx())
                        )
                    }
                    Text(
                        text = "iWΛY",
                        color = Color(0xFFFFE5B5),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Box(
                        Modifier.align(Alignment.BottomCenter).size(5.dp)
                            .clip(CircleShape).background(Color(0xFFFFE5B5))
                    )
                }
                Box(Modifier.size(3.dp).clip(CircleShape).background(Color(0xFFE7E7E7)))
            }

            // Stationary tonearm: it rests on the spinning record but does not rotate with it.
            Canvas(Modifier.fillMaxSize()) {
                val unit = size.minDimension
                val radius = unit * 0.39f
                val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                val pivot = androidx.compose.ui.geometry.Offset(
                    center.x + radius * 0.91f,
                    center.y - radius * 0.66f
                )
                val stylus = androidx.compose.ui.geometry.Offset(
                    center.x + radius * 0.37f,
                    center.y - radius * 0.24f
                )
                val cap = StrokeCap.Round

                // Subtle shadow gives the arm a raised, physical look.
                drawLine(Color.Black.copy(alpha = 0.85f), pivot, stylus, radius * 0.075f, cap)
                drawLine(Color(0xFF555B63), pivot, stylus, radius * 0.052f, cap)
                drawLine(Color(0xFFE1E5EA), pivot, stylus, radius * 0.020f, cap)
                drawLine(
                    Color(0xFFFFF3D8), stylus,
                    androidx.compose.ui.geometry.Offset(stylus.x - radius * 0.025f, stylus.y + radius * 0.075f),
                    radius * 0.012f, cap
                )

                // Headshell and tiny stylus.
                drawLine(
                    Color(0xFFB8BEC6), stylus,
                    androidx.compose.ui.geometry.Offset(stylus.x - radius * 0.055f, stylus.y + radius * 0.075f),
                    radius * 0.070f, cap
                )
                drawLine(
                    Color(0xFF272B31),
                    androidx.compose.ui.geometry.Offset(stylus.x - radius * 0.035f, stylus.y + radius * 0.055f),
                    androidx.compose.ui.geometry.Offset(stylus.x - radius * 0.012f, stylus.y + radius * 0.12f),
                    radius * 0.012f, cap
                )

                // Pivot housing and counterweight.
                drawCircle(Color(0xFF08090B), radius * 0.105f, pivot)
                drawCircle(Color(0xFF9EA5AE), radius * 0.078f, pivot, style = Stroke(radius * 0.018f))
                drawCircle(Color(0xFF343A42), radius * 0.047f, pivot)
                drawCircle(Color(0xFFE2E5E9), radius * 0.018f, pivot)
                val counterweight = androidx.compose.ui.geometry.Offset(
                    pivot.x + radius * 0.105f, pivot.y - radius * 0.055f
                )
                drawLine(Color(0xFF747B84), pivot, counterweight, radius * 0.105f, cap)
                drawCircle(Color(0xFFBFC5CC), radius * 0.075f, counterweight)
                drawCircle(Color(0xFF555C65), radius * 0.055f, counterweight)
            }
        }
    }
}
