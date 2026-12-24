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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Constant-speed vinyl rotation. It pauses at its current angle with playback. */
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
                            Color(0xFF303236), Color(0xFF17191C),
                            Color(0xFF08090B), Color(0xFF020203)
                        ),
                        center = center,
                        radius = radius * 1.12f
                    ),
                    radius = radius * 0.985f,
                    center = center
                )
                drawCircle(
                    color = Color(0xFF777B80).copy(alpha = 0.38f),
                    radius = radius * 0.965f,
                    center = center,
                    style = Stroke(width = radius * 0.012f)
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.8f),
                    radius = radius * 0.925f,
                    center = center,
                    style = Stroke(width = radius * 0.018f)
                )

                // Fine, closely spaced grooves.
                for (i in 0 until 22) {
                    val grooveRadius = radius * (0.43f + i * 0.022f)
                    val alpha = if (i % 2 == 0) 0.17f else 0.075f
                    drawCircle(
                        color = Color(0xFFB8BBC0).copy(alpha = alpha),
                        radius = grooveRadius,
                        center = center,
                        style = Stroke(width = radius * 0.0032f)
                    )
                }

                // A restrained studio-light reflection on the vinyl surface.
                drawArc(
                    color = Color.White.copy(alpha = 0.10f),
                    startAngle = 208f,
                    sweepAngle = 66f,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(
                        center.x - radius * 0.82f, center.y - radius * 0.82f
                    ),
                    size = androidx.compose.ui.geometry.Size(radius * 1.64f, radius * 1.64f),
                    style = Stroke(width = radius * 0.075f)
                )
            }

            // The printed centre label rotates with the record.
            Box(
                modifier = Modifier.fillMaxSize(0.39f).clip(CircleShape).background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF353B42), Color(0xFF171D24), Color(0xFF080B10))
                    )
                ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color(0xFFB7A27A).copy(alpha = 0.92f),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.12f),
                        radius = size.minDimension * 0.39f,
                        style = Stroke(width = 0.7.dp.toPx())
                    )
                }
                Text(
                    text = "iWΛY",
                    color = Color(0xFFE9D9B7),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Box(
                    Modifier.align(Alignment.BottomCenter).size(5.dp)
                        .clip(CircleShape).background(Color(0xFFE9D9B7))
                )
            }

            Box(
                Modifier.size(3.dp).clip(CircleShape).background(Color(0xFFE7E7E7))
            )
        }
    }
}
