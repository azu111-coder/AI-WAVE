
package com.aiwave.app.visualizer

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalView
import android.view.View
import androidx.compose.ui.graphics.graphicsLayer

@Composable
fun ShowModeScreen(
    selectedMode: VisualizerMode,
    onModeSelected: (VisualizerMode) -> Unit,
    trackTitle: String,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onExit: () -> Unit
) {
    var controlsVisible by remember {
        mutableStateOf(true)
    }

    var dragAmount by remember {
        mutableFloatStateOf(0f)
    }

    val view = LocalView.current

    DisposableEffect(Unit) {
        val window = (view.context as? android.app.Activity)?.window

        window?.decorView?.systemUiVisibility =
            (
                View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )

        onDispose {
            window?.decorView?.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                clip = true
            }
            .pointerInput(selectedMode) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, amount ->
                        dragAmount += amount
                    },
                    onDragEnd = {
                        if (dragAmount < -70f) {
                            onModeSelected(
                                VisualizerPresets.next(selectedMode)
                            )
                        } else if (dragAmount > 70f) {
                            onModeSelected(
                                VisualizerPresets.previous(selectedMode)
                            )
                        }

                        dragAmount = 0f
                    }
                )
            }
            .clickable {
                controlsVisible = !controlsVisible
            }
    ) {

        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxSize()
        ) {
            VisualizerPreview(selectedMode)
        }

        if (controlsVisible) {

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(24.dp)
            ) {
                Text(
                    text = "iWay SHOW MODE",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = selectedMode.title,
                    color = Color(0xFF35E879),
                    fontSize = 12.sp
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = trackTitle,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(30.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isPlaying) "PAUSE" else "PLAY",
                        color = Color(0xFF35E879),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            onPlayPause()
                        }
                    )

                    Text(
                        text = "EXIT",
                        color = Color.White,
                        fontSize = 14.sp,
                        modifier = Modifier.clickable {
                            onExit()
                        }
                    )
                }

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "SWIPE LEFT / RIGHT TO CHANGE VISUAL",
                    color = Color.Gray,
                    fontSize = 9.sp
                )
            }
        }
    }
}
