package com.aiwave.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ThemeEditorScreen(
    design: PlayerDesign,
    onDesignChange: (PlayerDesign) -> Unit,
    onReset: () -> Unit
) {
    val backgrounds = listOf(0xFF000000, 0xFF101820, 0xFF171321, 0xFF20130F, 0xFFF2F2F2, 0xFFE7E0D5, 0xFF14251F)
    val accents = listOf(0xFFFFFFFF, 0xFF39F58A, 0xFF00D9FF, 0xFFFF4FD8, 0xFFFFB84D, 0xFFFF5555, 0xFFB69CFF, 0xFF171717)
    val ink = if (design.backgroundColor == 0xFFF2F2F2L || design.backgroundColor == 0xFFF2F3F5L || design.backgroundColor == 0xFFE7E0D5L) Color(0xFF171717) else Color.White
    val muted = ink.copy(alpha = 0.58f)

    Column(
        Modifier.fillMaxSize().background(design.background).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("THEME ATELIER", color = ink, fontSize = 23.sp, letterSpacing = 2.sp)
                Text("СОБЕРИ СВОЮ АТМОСФЕРУ iWAY", color = muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
            }
            TextButton(onClick = onReset) { Text("СБРОСИТЬ", color = design.accent) }
        }

        EditorSection("КОЛЛЕКЦИЯ ТЕМ", "Шесть цельных оформлений. Выбор меняет атмосферу всего интерфейса.", ink, muted) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ThemePackCatalog.all.forEach { pack ->
                    ThemePackCard(
                        pack = pack,
                        selected = design.themeId == pack.id
                    ) {
                        onDesignChange(
                            pack.design.copy(
                                textScale = design.textScale,
                                controlScale = design.controlScale,
                                visualizerScale = design.visualizerScale,
                                panelAlpha = design.panelAlpha,
                                artworkAlpha = design.artworkAlpha,
                                controlAlpha = design.controlAlpha,
                                iconAlpha = design.iconAlpha,
                                buttonAlpha = design.buttonAlpha,
                                progressAlpha = design.progressAlpha
                            )
                        )
                    }
                }
            }
        }

        EditorSection("ВИД ГЛАВНОГО ПЛЕЕРА", "Выбери расположение и настроение экрана воспроизведения", ink, muted) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "ORIGINAL" to "Классический — обложка, дорожка и крупные кнопки",
                    "PURE" to "PURE — светлый экран и дуговой индикатор прогресса",
                    "NEON" to "Неон — тёмный экран с яркими акцентами",
                    "MINIMAL" to "Минимализм — компактный и спокойный интерфейс"
                ).forEach { (style, description) ->
                    val selected = design.playerStyle == style
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (selected) design.accent.copy(alpha = 0.14f) else design.panel)
                            .clickable {
                                onDesignChange(
                                    when (style) {
                                        "PURE" -> design.copy(playerStyle = style, backgroundColor = 0xFFF2F3F5, panelColor = 0xFFFFFFFF, accentColor = 0xFF111827, pixelFont = false, cornerRadius = 30f)
                                        "NEON" -> design.copy(playerStyle = style, backgroundColor = 0xFF080B14, panelColor = 0xFF151B2B, accentColor = 0xFF39F58A, pixelFont = true, cornerRadius = 16f)
                                        "MINIMAL" -> design.copy(playerStyle = style, backgroundColor = 0xFF000000, panelColor = 0xFF101010, accentColor = 0xFFFFFFFF, cornerRadius = 4f)
                                        else -> design.copy(playerStyle = style)
                                    }
                                )
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                when (style) {
                                    "ORIGINAL" -> "КЛАССИЧЕСКИЙ"
                                    "PURE" -> "PURE"
                                    "NEON" -> "НЕОН"
                                    else -> "МИНИМАЛИЗМ"
                                },
                                color = ink, fontSize = 11.sp
                            )
                            Text(description, color = muted, fontSize = 9.sp)
                        }
                        if (selected) Text("✓", color = design.accent, fontSize = 18.sp)
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(design.cornerRadius.dp)).background(design.panel).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("ПРЕДПРОСМОТР", color = muted, fontSize = 9.sp, letterSpacing = 2.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size((54 * design.controlScale).dp).clip(RoundedCornerShape((design.cornerRadius * 0.7f).dp)).background(design.accent), contentAlignment = Alignment.Center) {
                    Text("▶", color = design.background, fontSize = (20 * design.controlScale).sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("ВАШ ТРЕК", color = ink, fontSize = (14 * design.textScale).sp)
                    Text("МУЗЫКА / iWAY", color = muted, fontSize = (9 * design.textScale).sp)
                }
                Text("•••", color = design.accent, fontSize = 18.sp)
            }
            Box(Modifier.fillMaxWidth().height((5 * design.visualizerScale).dp).clip(CircleShape).background(ink.copy(alpha = 0.12f))) {
                Box(Modifier.fillMaxWidth(0.68f).fillMaxHeight().clip(CircleShape).background(design.accent))
            }
        }

        EditorSection("ФОН", "Выбери основной фон", ink, muted) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                backgrounds.forEach { color ->
                    ColorChoice(color, design.backgroundColor == color) {
                        onDesignChange(design.copy(backgroundColor = color, panelColor = if (color == 0xFFF2F2F2L || color == 0xFFE7E0D5L) 0xFFE0E0E0 else 0xFF202020))
                    }
                }
            }
        }

        EditorSection("ЦВЕТ АКЦЕНТА", "Цвет, который задаёт характер интерфейса", ink, muted) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                accents.forEach { color -> ColorChoice(color, design.accentColor == color) { onDesignChange(design.copy(accentColor = color)) } }
            }
        }

        EditorSection("ТЕКСТ И ШРИФТЫ", "Настрой размер текста", ink, muted) {
            ValueSlider("РАЗМЕР ТЕКСТА", design.textScale, 0.8f, 1.4f, "${(design.textScale * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(textScale = it))
            }
            SettingsSwitch("ПИКСЕЛЬНЫЙ ШРИФТ", design.pixelFont, ink, design.accent) {
                onDesignChange(design.copy(pixelFont = it))
            }
        }

        EditorSection("ЭЛЕМЕНТЫ УПРАВЛЕНИЯ", "Настрой размер и форму кнопок", ink, muted) {
            ValueSlider("РАЗМЕР КНОПОК", design.controlScale, 0.75f, 1.4f, "${(design.controlScale * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(controlScale = it))
            }
            ValueSlider("СКРУГЛЕНИЕ УГЛОВ", design.cornerRadius, 0f, 28f, "${design.cornerRadius.toInt()} dp", ink, design.accent) {
                onDesignChange(design.copy(cornerRadius = it))
            }
        }

        EditorSection("ВИЗУАЛИЗАТОР", "Настрой размер визуализации", ink, muted) {
            ValueSlider("РАЗМЕР ВИЗУАЛИЗАТОРА", design.visualizerScale, 0.6f, 1.5f, "${(design.visualizerScale * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(visualizerScale = it))
            }
        }

        EditorSection("ПРОЗРАЧНОСТЬ", "Настрой прозрачность каждого слоя", ink, muted) {
            ValueSlider("ПАНЕЛИ", design.panelAlpha, 0.1f, 1f, "${(design.panelAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(panelAlpha = it))
            }
            ValueSlider("ОБЛОЖКА АЛЬБОМА", design.artworkAlpha, 0.1f, 1f, "${(design.artworkAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(artworkAlpha = it))
            }
            ValueSlider("ЭЛЕМЕНТЫ УПРАВЛЕНИЯ", design.controlAlpha, 0.1f, 1f, "${(design.controlAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(controlAlpha = it))
            }
            ValueSlider("ЗНАЧКИ КНОПОК", design.iconAlpha, 0.1f, 1f, "${(design.iconAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(iconAlpha = it))
            }
            ValueSlider("ФОН КНОПОК", design.buttonAlpha, 0f, 1f, "${(design.buttonAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(buttonAlpha = it))
            }
            ValueSlider("ПОЛОСКА ВОСПРОИЗВЕДЕНИЯ", design.progressAlpha, 0.1f, 1f, "${(design.progressAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(progressAlpha = it))
            }
        }

        Text("ТЕМЫ СОХРАНЯЮТСЯ АВТОМАТИЧЕСКИ. ВЫБЕРИ ГОТОВЫЙ СТИЛЬ ИЛИ ДОРАБОТАЙ ЕГО НИЖЕ.", color = muted, fontSize = 9.sp, letterSpacing = 1.sp)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun ThemePackCard(pack: ThemePack, selected: Boolean, onClick: () -> Unit) {
    val accent = Color(pack.design.accentColor)
    Column(
        Modifier
            .width(158.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(pack.design.backgroundBrush)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(9.dp).clip(CircleShape).background(accent)
            )
            Spacer(Modifier.weight(1f))
            if (selected) {
                Text("✓ ACTIVE", color = accent, fontSize = 8.sp, letterSpacing = 1.sp)
            } else {
                Text("PREVIEW", color = Color.White.copy(alpha = 0.48f), fontSize = 8.sp, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(pack.title, color = if (pack.id == "PURE") Color(0xFF172033) else Color.White, fontSize = 14.sp, letterSpacing = 1.2.sp)
        Text(pack.subtitle, color = if (pack.id == "PURE") Color(0xFF596273) else Color.White.copy(alpha = 0.62f), fontSize = 9.sp, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(pack.design.backgroundColor, pack.design.panelColor, pack.design.accentColor).forEach { swatch ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Color(swatch))
                )
            }
        }
    }
}

@Composable
private fun EditorSection(title: String, subtitle: String, ink: Color, muted: Color, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(title, color = ink, fontSize = 12.sp, letterSpacing = 2.sp)
        Text(subtitle, color = muted, fontSize = 9.sp)
        content()
    }
}

@Composable
private fun ColorChoice(color: Long, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(Color(color)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        if (selected) Text("✓", color = if (color == 0xFFFFFFFF || color == 0xFFF2F2F2 || color == 0xFFE7E0D5) Color.Black else Color.White)
    }
}

@Composable
private fun ValueSlider(label: String, value: Float, minimum: Float, maximum: Float, valueLabel: String, ink: Color, accent: Color, onChange: (Float) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = ink, fontSize = 9.sp, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
            Text(valueLabel, color = accent, fontSize = 10.sp)
        }
        Slider(value = value, onValueChange = onChange, valueRange = minimum..maximum, colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = ink.copy(alpha = 0.18f)))
    }
}

@Composable
private fun SettingsSwitch(title: String, checked: Boolean, ink: Color, accent: Color, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = ink, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = accent))
    }
}
