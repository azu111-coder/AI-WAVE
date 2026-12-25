package com.aiwave.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ThemeStoreScreen(
    design: PlayerDesign,
    onApplyTheme: (PlayerDesign) -> Unit,
    visualStyle: VisualizerStyle,
    onVisualStyleChange: (VisualizerStyle) -> Unit
) {
    val ink = Color.White
    val muted = ink.copy(alpha = 0.58f)
    Column(
        Modifier.fillMaxSize().background(design.backgroundBrush)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("THEME STORE", color = ink, fontSize = 25.sp, letterSpacing = 2.sp)
            Text("КОЛЛЕКЦИЯ ОФОРМЛЕНИЙ iWAY", color = muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
        }
        Text("ЦВЕТОВЫЕ ТЕМЫ", color = design.accent, fontSize = 13.sp, letterSpacing = 2.sp)
        Text("Выбери атмосферу интерфейса. Цвета, панели и акценты применяются сразу.", color = muted, fontSize = 11.sp)

        ThemePackCatalog.all.forEach { pack ->
            val variants = (0..2).map { ThemePackCatalog.variant(pack, it) }
            val selectedVariant = when {
                design.themeId == pack.id -> 0
                design.themeId.startsWith("${pack.id}_V") ->
                    (design.themeId.substringAfter("_V").toIntOrNull()?.minus(1) ?: 0).coerceIn(0, 2)
                else -> -1
            }
            val active = selectedVariant >= 0
            val activeDesign = if (active) variants[selectedVariant] else pack.design
            val accent = Color(activeDesign.accentColor)
            fun applyVariant(index: Int) {
                val chosen = variants[index]
                onApplyTheme(chosen.copy(
                    textScale = design.textScale, controlScale = design.controlScale,
                    visualizerScale = design.visualizerScale, panelAlpha = design.panelAlpha,
                    artworkAlpha = design.artworkAlpha, controlAlpha = design.controlAlpha,
                    iconAlpha = design.iconAlpha, buttonAlpha = design.buttonAlpha,
                    progressAlpha = design.progressAlpha
                ))
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(activeDesign.backgroundBrush)
                    .clickable { applyVariant(0) }.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(pack.title, color = Color.White, fontSize = 15.sp, letterSpacing = 1.4.sp)
                        Text(pack.subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
                    }
                    Text(if (active) "✓ ACTIVE" else "APPLY  →", color = accent, fontSize = 9.sp, letterSpacing = 1.sp)
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.22f)).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
                ) {
                    variants.forEachIndexed { index, variant ->
                        val chosen = selectedVariant == index
                        Box(
                            Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(7.dp))
                                .background(Color(variant.accentColor))
                                .then(if (chosen) Modifier.border(2.dp, Color.White, RoundedCornerShape(7.dp)) else Modifier)
                                .clickable { applyVariant(index) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (chosen) Text("✓", color = Color.White, fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                    }
                    Box(Modifier.weight(1.3f).height(34.dp).clip(RoundedCornerShape(7.dp))
                        .background(activeDesign.panel).padding(5.dp), contentAlignment = Alignment.Center) {
                        Text("iWΛY  ▶", color = accent, fontSize = 10.sp, letterSpacing = 1.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("ВИЗУАЛЬНЫЕ ТЕМЫ ПЛЕЕРА", color = design.accent, fontSize = 13.sp, letterSpacing = 2.sp)
        Text(
            "Выбери визуальный режим. Лучи реагируют на звук, а винил спокойно вращается во время воспроизведения. Цвет интерфейса берётся из активной темы.",
            color = muted, fontSize = 11.sp
        )
        VisualizerStyle.entries.forEach { style ->
            val active = visualStyle == style
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (active) design.accent.copy(alpha = 0.13f) else design.panel)
                    .clickable { onVisualStyleChange(style) }.padding(horizontal = 15.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center) {
                    Text(when (style) {
                        VisualizerStyle.RADIAL -> "✳"
                        VisualizerStyle.VINYL -> "◉"
                    }, color = design.accent, fontSize = 24.sp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(style.title, color = ink, fontSize = 12.sp, letterSpacing = 1.4.sp)
                    Text(style.subtitle, color = muted, fontSize = 10.sp)
                }
                Text(if (active) "✓ ACTIVE" else "SELECT", color = design.accent, fontSize = 9.sp, letterSpacing = 1.sp)
            }
        }
        Text("НОВЫЕ ВИЗУАЛЬНЫЕ РЕЖИМЫ БУДУТ ДОБАВЛЯТЬСЯ ОТДЕЛЬНО", color = muted, fontSize = 9.sp, letterSpacing = 1.sp)
        Spacer(Modifier.height(18.dp))
    }
}
