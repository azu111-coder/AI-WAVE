package com.aiwave.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

enum class VisualizerStyle(val id: String, val title: String, val subtitle: String) {
    RADIAL("RADIAL", "RADIAL", "Лучевой спектр"),
    VINYL("VINYL", "VINYL", "Вращающаяся виниловая пластинка");

    companion object {
        fun fromId(id: String?): VisualizerStyle =
            entries.firstOrNull { it.id == id } ?: RADIAL
    }
}

/** Visual scenes use the Media3 PCM tap only. No microphone permission is needed. */
@Composable
fun AudioReactiveRays(
    modifier: Modifier = Modifier,
    sessionId: Int,
    isPlaying: Boolean,
    style: VisualizerStyle = VisualizerStyle.RADIAL
) {
    when (style) {
        VisualizerStyle.RADIAL -> {
            val accent = LocalPlayerDesign.current.accent
            OpenGlRadialVisualizer(
                modifier = modifier,
                sessionId = sessionId,
                isPlaying = isPlaying,
                accentRed = accent.red,
                accentGreen = accent.green,
                accentBlue = accent.blue
            )
        }
        VisualizerStyle.VINYL -> VinylVisualizer(
            modifier = modifier,
            isPlaying = isPlaying
        )
    }
}
