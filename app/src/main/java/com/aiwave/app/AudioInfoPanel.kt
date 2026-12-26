package com.aiwave.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AudioInfoPanel(
    info: AudioFormatInfo,
    accent: Color,
    muted: Color,
    panel: Color
) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(panel.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("ФОРМАТ", color = muted, fontSize = 9.sp)
            Text(info.format, color = accent, fontSize = 10.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("КАЧЕСТВО", color = muted, fontSize = 9.sp)
            Text(if (info.lossless) "LOSSLESS" else "COMPRESSED", color = accent, fontSize = 10.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("БИТРЕЙТ", color = muted, fontSize = 9.sp)
            Text(info.bitrate, color = accent, fontSize = 10.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("ЧАСТОТА", color = muted, fontSize = 9.sp)
            Text(info.sampleRate, color = accent, fontSize = 10.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("РАЗРЯДНОСТЬ", color = muted, fontSize = 9.sp)
            Text(info.bitDepth, color = accent, fontSize = 10.sp)
        }
    }
}
