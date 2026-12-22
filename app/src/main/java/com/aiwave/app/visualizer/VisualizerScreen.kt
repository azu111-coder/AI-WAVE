
package com.aiwave.app.visualizer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
private val Black = Color(0xFF050505)
private val White = Color(0xFFF5F5F5)
private val Green = Color(0xFF35E879)
private val Red = Color(0xFFFF4545)

@Composable
fun VisualizerScreen(
    selectedMode: VisualizerMode,
    onModeSelected: (VisualizerMode) -> Unit,
    onOpenShowMode: () -> Unit,
    modifier: Modifier = Modifier
)
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Black)
            .padding(20.dp)
    ) {
        Text(
            text = "VISUAL LAB",
            color = White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "SHAPE YOUR SOUND",
            color = Green,
            fontSize = 11.sp,
            letterSpacing = 3.sp
        )

        Spacer(Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .background(
                    Color(0xFF111111),
                    RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
           
        VisualizerPreview(selectedMode)Text(
    text = "OPEN SHOW MODE  ↗",
    color = Color.Black,
    fontSize = 13.sp,
    fontWeight = FontWeight.Bold,
    modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 12.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(Color.White)
        .clickable { onOpenShowMode() }
        .padding(16.dp),
    textAlign = TextAlign.Center
)
        }
        

        Spacer(Modifier.height(24.dp))

        Text(
            text = "CHOOSE YOUR VISUAL",
            color = White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(VisualizerPresets.allModes) { mode ->

                val selected = mode == selectedMode

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (selected) Color(0xFF193324)
                            else Color(0xFF151515),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            onModeSelected(mode)
                        }
                        .padding(16.dp)
                ) {
                    Text(
                        text = mode.title,
                        color = if (selected) Green else White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(Modifier.height(5.dp))

                    Text(
                        text = mode.description,
                        color = Color.Gray,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
fun VisualizerPreview(mode: VisualizerMode) {

    val transition = rememberInfiniteTransition(label = "preview")

    val animation by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 900,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "level"
    )

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        val centerX = size.width / 2
        val centerY = size.height / 2

        when (mode) {

            VisualizerMode.OFF -> Unit

            VisualizerMode.DUAL_VU -> {
                val barWidth = size.width * 0.8f
                val startX = (size.width - barWidth) / 2

                repeat(2) { row ->
                    val y = centerY + (row - 0.5f) * 35.dp.toPx()
                    val level = animation * barWidth

                    drawLine(
                        color = Color.DarkGray,
                        start = Offset(startX, y),
                        end = Offset(startX + barWidth, y),
                        strokeWidth = 9.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    drawLine(
                        color = Green,
                        start = Offset(startX, y),
                        end = Offset(startX + level, y),
                        strokeWidth = 9.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    if (level > barWidth * 0.75f) {
                        drawCircle(
                            Red,
                            radius = 4.dp.toPx(),
                            center = Offset(startX + level, y)
                        )
                    }
                }
            }

            VisualizerMode.WAVE -> {
                val points = 80
                val amplitude = size.height * 0.35f

                for (i in 0 until points - 1) {
                    val x1 = size.width * i / points
                    val x2 = size.width * (i + 1) / points

                    val y1 = centerY +
                        kotlin.math.sin(i * 0.25f * animation) * amplitude

                    val y2 = centerY +
                        kotlin.math.sin((i + 1) * 0.25f * animation) * amplitude

                    drawLine(
                        Green,
                        Offset(x1, y1),
                        Offset(x2, y2),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }

            VisualizerMode.SPECTRUM -> {
                val bars = 32
                val spacing = size.width / bars

                repeat(bars) { i ->
                    val height = size.height *
                        (0.15f + 0.65f *
                            kotlin.math.abs(
                                kotlin.math.sin(i * 0.35f + animation)
                            )
                        )

                    drawLine(
                        Green,
                        Offset(i * spacing, size.height),
                        Offset(i * spacing, size.height - height),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            VisualizerMode.VINYL -> {
                val radius = size.height * 0.4f

                drawCircle(
                    Color(0xFF252525),
                    radius,
                    Offset(centerX, centerY)
                )

                repeat(5) { i ->
                    drawCircle(
                        Color.Gray,
                        radius * (0.35f + i * 0.12f),
                        Offset(centerX, centerY),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 1.dp.toPx()
                        )
                    )
                }

                drawCircle(
                    Green,
                    radius * 0.12f,
                    Offset(centerX, centerY)
                )
            }

            VisualizerMode.PARTICLES -> {
                repeat(35) { i ->
                    val x = (i * 47f * animation) % size.width
                    val y = (i * 29f) % size.height

                    drawCircle(
                        Green,
                        radius = (2 + i % 4).dp.toPx(),
                        center = Offset(x, y)
                    )
                }
            }

            VisualizerMode.MATRIX -> {
                repeat(12) { column ->
                    repeat(7) { row ->
                        val x = column * size.width / 12
                        val y = (row * 24f + animation * 35f) % size.height

                        drawCircle(
                            if (row == 0) White else Green,
                            radius = 2.dp.toPx(),
                            center = Offset(x, y)
                        )
                    }
                }
            }
        }
    }
}
