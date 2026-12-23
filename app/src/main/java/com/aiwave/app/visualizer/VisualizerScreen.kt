package com.aiwave.app.visualizer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Black = Color(0xFF050807)
private val White = Color(0xFFF4F7F5)
private val Green = Color(0xFF39F58A)
private val Panel = Color(0xFF101915)

@Composable
fun VisualizerScreen(
    selectedMode: VisualizerMode,
    onModeSelected: (VisualizerMode) -> Unit,
    onOpenShowMode: () -> Unit,
    sessionId: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().background(Black).padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Text("ВИЗУАЛЬНАЯ СТУДИЯ", color = White, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        Text("ВИЗУАЛИЗАЦИЯ В РЕАЛЬНОМ ВРЕМЕНИ", color = Green, fontSize = 10.sp, letterSpacing = 3.sp)
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth().height(205.dp).clip(RoundedCornerShape(20.dp))
                .background(Panel)
        ) {
            AudioVisualizer(selectedMode, sessionId, Modifier.fillMaxSize())
            Text("СЕЙЧАС / ${selectedMode.title}", Modifier.align(Alignment.TopStart).padding(14.dp), color = Green, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(White)
                .clickable { onOpenShowMode() }.padding(vertical = 15.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("ОТКРЫТЬ ПОЛНОЭКРАННЫЙ РЕЖИМ ↗", color = Black, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
        }
        Spacer(Modifier.height(22.dp))
        Text("ВЫБЕРИ ВИЗУАЛИЗАЦИЮ", color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(VisualizerPresets.allModes) { mode ->
                val selected = mode == selectedMode
                Row(
                    Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (selected) Color(0xFF14291E) else Panel)
                        .clickable { onModeSelected(mode) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VisualModeGlyph(mode, selected)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(mode.title, color = if (selected) Green else White, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 0.6.sp)
                        Text(mode.description, color = Color(0xFF87958D), fontSize = 8.sp, lineHeight = 11.sp, maxLines = 2)
                    }
                }
            }
        }
    }
}
