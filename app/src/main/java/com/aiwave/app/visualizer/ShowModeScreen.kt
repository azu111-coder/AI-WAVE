package com.aiwave.app.visualizer

import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aiwave.app.LocalPlayerDesign

@Composable
fun ShowModeScreen(
    selectedMode: VisualizerMode,
    onModeSelected: (VisualizerMode) -> Unit,
    trackTitle: String,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onExit: () -> Unit,
    sessionId: Int
) {
    val design = LocalPlayerDesign.current
    val ink = design.accent
    var controlsVisible by remember { mutableStateOf(true) }
    var dragAmount by remember { mutableFloatStateOf(0f) }
    val view = LocalView.current

    DisposableEffect(Unit) {
        val window = (view.context as? android.app.Activity)?.window
        window?.decorView?.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        onDispose { window?.decorView?.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE }
    }

    Box(
        Modifier.fillMaxSize().background(design.backgroundBrush).graphicsLayer { clip = true }
            .pointerInput(selectedMode) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, amount -> dragAmount += amount },
                    onDragEnd = {
                        if (dragAmount < -65f) onModeSelected(VisualizerPresets.next(selectedMode))
                        else if (dragAmount > 65f) onModeSelected(VisualizerPresets.previous(selectedMode))
                        dragAmount = 0f
                    }
                )
            }.clickable { controlsVisible = !controlsVisible }
    ) {
        AudioVisualizer(selectedMode, sessionId, Modifier.fillMaxSize())
        if (controlsVisible) {
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth().padding(22.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("iWΛY / РЕЖИМ ШОУ", color = ink, fontSize = 15.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
                    Text(selectedMode.title, color = ink, fontSize = 10.sp, letterSpacing = 2.sp)
                }
                Spacer(Modifier.weight(1f))
                Text("СКРЫТЬ", color = ink.copy(alpha = 0.62f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(design.panel.copy(alpha = 0.94f)).padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(trackTitle, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(34.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isPlaying) "Ⅱ  ПАУЗА" else "▶  ИГРАТЬ", color = Color(0xFF39F58A), fontSize = 15.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.clickable { onPlayPause() })
                    Text("ВЫХОД", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onExit() })
                }
                Spacer(Modifier.height(8.dp))
                Text("СВАЙП — СМЕНИТЬ ВИЗУАЛИЗАЦИЮ · КАСАНИЕ — СКРЫТЬ КНОПКИ", color = ink.copy(alpha = 0.54f), fontSize = 8.sp, letterSpacing = 1.sp)
            }
        }
    }
}
