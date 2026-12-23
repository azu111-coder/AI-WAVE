package com.aiwave.app

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class PlayerDesign(
    val backgroundColor: Long = 0xFF000000,
    val panelColor: Long = 0xFF151515,
    val accentColor: Long = 0xFFFFFFFF,
    val textScale: Float = 1f,
    val controlScale: Float = 1f,
    val visualizerScale: Float = 1f,
    val cornerRadius: Float = 12f,
    val pixelFont: Boolean = true
) {
    val background: Color get() = Color(backgroundColor)
    val panel: Color get() = Color(panelColor)
    val accent: Color get() = Color(accentColor)
}

val LocalPlayerDesign = staticCompositionLocalOf { PlayerDesign() }

object PlayerDesignSettings {
    private const val PREFS = "iway_player_design"

    fun load(context: Context): PlayerDesign {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return PlayerDesign(
            backgroundColor = p.getLong("background", 0xFF000000),
            panelColor = p.getLong("panel", 0xFF151515),
            accentColor = p.getLong("accent", 0xFFFFFFFF),
            textScale = p.getFloat("text_scale", 1f).coerceIn(0.8f, 1.4f),
            controlScale = p.getFloat("control_scale", 1f).coerceIn(0.75f, 1.4f),
            visualizerScale = p.getFloat("visualizer_scale", 1f).coerceIn(0.6f, 1.5f),
            cornerRadius = p.getFloat("corner_radius", 12f).coerceIn(0f, 28f),
            pixelFont = p.getBoolean("pixel_font", true)
        )
    }

    fun save(context: Context, design: PlayerDesign) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("background", design.backgroundColor)
            .putLong("panel", design.panelColor)
            .putLong("accent", design.accentColor)
            .putFloat("text_scale", design.textScale)
            .putFloat("control_scale", design.controlScale)
            .putFloat("visualizer_scale", design.visualizerScale)
            .putFloat("corner_radius", design.cornerRadius)
            .putBoolean("pixel_font", design.pixelFont)
            .apply()
    }

    fun defaults(context: Context): PlayerDesign {
        val design = PlayerDesign()
        save(context, design)
        return design
    }
}
