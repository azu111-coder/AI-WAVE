package com.aiwave.app

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

data class PlayerDesign(
    val backgroundColor: Long = 0xFF000000,
    val panelColor: Long = 0xFF151515,
    val accentColor: Long = 0xFFFFFFFF,
    val textScale: Float = 1f,
    val controlScale: Float = 1f,
    val visualizerScale: Float = 1f,
    val cornerRadius: Float = 12f,
    val panelAlpha: Float = 0.88f,
    val artworkAlpha: Float = 1f,
    val controlAlpha: Float = 1f,
    val iconAlpha: Float = 1f,
    val buttonAlpha: Float = 0.18f,
    val progressAlpha: Float = 0.9f,
    val pixelFont: Boolean = true,
    val playerStyle: String = "ORIGINAL",
    val controlStyle: String = "MINIMAL_GLASS",
    val themeId: String = "MONOLITH"
) {
    val background: Color get() = Color(backgroundColor)
    val panel: Color get() = Color(panelColor).copy(alpha = panelAlpha)
    val accent: Color get() = Color(accentColor).copy(alpha = controlAlpha)

    // Each theme owns its own atmospheric background. This stays in Compose:
    // no image decoding, network requests, or impact on the playback pipeline.
    val backgroundBrush: Brush
        get() {
            val baseThemeId = themeId.substringBefore("_V")
            val variant = themeId.substringAfter("_V", "1").toIntOrNull() ?: 1
            return if (variant > 1) {
                Brush.verticalGradient(listOf(Color(backgroundColor), Color(panelColor), Color(backgroundColor)))
            } else when (baseThemeId) {
                "CYBERPUNK" -> Brush.verticalGradient(listOf(Color(0xFF080B18), Color(0xFF17102A), Color(0xFF05070D)))
                "DEEP_SPACE" -> Brush.verticalGradient(listOf(Color(0xFF050816), Color(0xFF101A38), Color(0xFF070611)))
                "AURORA" -> Brush.verticalGradient(listOf(Color(0xFF061714), Color(0xFF0B2829), Color(0xFF050C12)))
                "AMBER_FILM" -> Brush.verticalGradient(listOf(Color(0xFF1A100B), Color(0xFF2A1B12), Color(0xFF090807)))
                "PURE" -> Brush.verticalGradient(listOf(Color(0xFF101216), Color(0xFF1C222A), Color(0xFF080A0D)))
                else -> Brush.verticalGradient(listOf(Color(backgroundColor), Color(panelColor), Color(backgroundColor)))
            }
        }
}

data class ThemePack(
    val id: String,
    val title: String,
    val subtitle: String,
    val design: PlayerDesign
)

object ThemePackCatalog {
    val all = listOf(
        ThemePack(
            "MONOLITH", "MONOLITH", "Чёрный металл · серебро",
            PlayerDesign(
                backgroundColor = 0xFF08090B, panelColor = 0xFF17191D,
                accentColor = 0xFFE7E9ED, pixelFont = true, playerStyle = "ORIGINAL",
                themeId = "MONOLITH"
            )
        ),
        ThemePack(
            "CYBERPUNK", "CYBERPUNK", "Ночной город · неон",
            PlayerDesign(
                backgroundColor = 0xFF080B18, panelColor = 0xFF171329,
                accentColor = 0xFF55E6FF, pixelFont = true, playerStyle = "NEON",
                buttonAlpha = 0.24f, themeId = "CYBERPUNK"
            )
        ),
        ThemePack(
            "DEEP_SPACE", "DEEP SPACE", "Космос · глубокий синий",
            PlayerDesign(
                backgroundColor = 0xFF050816, panelColor = 0xFF111A35,
                accentColor = 0xFF9AABFF, pixelFont = false, playerStyle = "MINIMAL",
                visualizerScale = 1.12f, themeId = "DEEP_SPACE"
            )
        ),
        ThemePack(
            "AURORA", "AURORA", "Северное сияние · бирюза",
            PlayerDesign(
                backgroundColor = 0xFF061714, panelColor = 0xFF102927,
                accentColor = 0xFF72F0C0, pixelFont = false, playerStyle = "ORIGINAL",
                visualizerScale = 1.15f, themeId = "AURORA"
            )
        ),
        ThemePack(
            "AMBER_FILM", "AMBER FILM", "Тёплая плёнка · янтарь",
            PlayerDesign(
                backgroundColor = 0xFF1A100B, panelColor = 0xFF2A1B12,
                accentColor = 0xFFFFC078, pixelFont = false, playerStyle = "MINIMAL",
                cornerRadius = 18f, themeId = "AMBER_FILM"
            )
        ),
        ThemePack(
            "PURE", "PURE", "Светлый минимализм",
            PlayerDesign(
                backgroundColor = 0xFF101216, panelColor = 0xFF1C222A,
                accentColor = 0xFFE7E9ED, pixelFont = false, playerStyle = "PURE",
                cornerRadius = 24f, buttonAlpha = 0.10f, themeId = "PURE"
            )
        )
    )

    fun variant(pack: ThemePack, index: Int): PlayerDesign {
        val palettes: List<Triple<Long, Long, Long>> = when (pack.id) {
            "MONOLITH" -> listOf(
                Triple(0xFF08090B, 0xFF17191D, 0xFFE7E9ED),
                Triple(0xFF111418, 0xFF242A30, 0xFFB8C0CC),
                Triple(0xFF030405, 0xFF0C0F12, 0xFF858D98)
            )
            "CYBERPUNK" -> listOf(
                Triple(0xFF080B18, 0xFF171329, 0xFF55E6FF),
                Triple(0xFF0A1020, 0xFF101B35, 0xFF328BA8),
                Triple(0xFF040710, 0xFF0A1020, 0xFF174B66)
            )
            "DEEP_SPACE" -> listOf(
                Triple(0xFF050816, 0xFF111A35, 0xFF9AABFF),
                Triple(0xFF080D20, 0xFF151D3B, 0xFF657BC9),
                Triple(0xFF02040C, 0xFF080E1D, 0xFF394D91)
            )
            "AURORA" -> listOf(
                Triple(0xFF061714, 0xFF102927, 0xFF72F0C0),
                Triple(0xFF04110F, 0xFF0B201D, 0xFF3BAF91),
                Triple(0xFF020907, 0xFF071411, 0xFF1F6B59)
            )
            "AMBER_FILM" -> listOf(
                Triple(0xFF1A100B, 0xFF2A1B12, 0xFFFFC078),
                Triple(0xFF130B07, 0xFF21140C, 0xFFC9823E),
                Triple(0xFF090604, 0xFF150D08, 0xFF80502A)
            )
            else -> listOf(
                Triple(0xFF101216, 0xFF1C222A, 0xFFE7E9ED),
                Triple(0xFF171B20, 0xFF252C35, 0xFFB9C1CB),
                Triple(0xFF080A0D, 0xFF11161C, 0xFF828D9B)
            )
        }
        val safeIndex = index.coerceIn(0, 2)
        val palette = palettes[safeIndex]
        return pack.design.copy(
            backgroundColor = palette.first,
            panelColor = palette.second,
            accentColor = palette.third,
            themeId = "${pack.id}_V${safeIndex + 1}"
        )
    }

    fun find(id: String): ThemePack = all.firstOrNull { it.id == id || id.startsWith("${it.id}_V") } ?: all.first()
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
            panelAlpha = p.getFloat("panel_alpha", 0.88f).coerceIn(0.1f, 1f),
            artworkAlpha = p.getFloat("artwork_alpha", 1f).coerceIn(0.1f, 1f),
            controlAlpha = p.getFloat("control_alpha", 1f).coerceIn(0.1f, 1f),
            iconAlpha = p.getFloat("icon_alpha", 1f).coerceIn(0.1f, 1f),
            buttonAlpha = p.getFloat("button_alpha", 0.18f).coerceIn(0f, 1f),
            progressAlpha = p.getFloat("progress_alpha", 0.9f).coerceIn(0.1f, 1f),
            pixelFont = p.getBoolean("pixel_font", true),
            playerStyle = p.getString("player_style", "ORIGINAL") ?: "ORIGINAL",
            controlStyle = p.getString("control_style", "MINIMAL_GLASS") ?: "MINIMAL_GLASS",
            themeId = p.getString("theme_id", "MONOLITH") ?: "MONOLITH"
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
            .putFloat("panel_alpha", design.panelAlpha)
            .putFloat("artwork_alpha", design.artworkAlpha)
            .putFloat("control_alpha", design.controlAlpha)
            .putFloat("icon_alpha", design.iconAlpha)
            .putFloat("button_alpha", design.buttonAlpha)
            .putFloat("progress_alpha", design.progressAlpha)
            .putBoolean("pixel_font", design.pixelFont)
            .putString("player_style", design.playerStyle)
            .putString("control_style", design.controlStyle)
            .putString("theme_id", design.themeId)
            .apply()
    }

    fun defaults(context: Context): PlayerDesign {
        val design = PlayerDesign()
        save(context, design)
        return design
    }
}
