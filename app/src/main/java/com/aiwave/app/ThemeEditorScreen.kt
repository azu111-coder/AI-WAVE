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
        Modifier.fillMaxSize().background(design.backgroundBrush).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("THEME ATELIER", color = ink, fontSize = 23.sp, letterSpacing = 2.sp)
                Text("СОБЕРИ СВОЮ АТМОСФЕРУ iWAY", color = muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
            }
            TextButton(onClick = onReset) { Text("СБРОСИТЬ", color = design.accent) }
        }

        EditorSection("СТИЛЬ УПРАВЛЕНИЯ ПЛЕЕРОМ", "Выбери оформление кнопок воспроизведения", ink, muted) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ControlStyleChoice("MINIMAL", "◁   ●   ▷", design.controlStyle == "MINIMAL_GLASS", ink, design.accent, Modifier.weight(1f)) {
                    onDesignChange(design.copy(controlStyle = "MINIMAL_GLASS"))
                }
                ControlStyleChoice("SIGNATURE", "◁  ◎  ▷", design.controlStyle == "IWAY_SIGNATURE", ink, design.accent, Modifier.weight(1f)) {
                    onDesignChange(design.copy(controlStyle = "IWAY_SIGNATURE"))
                }
                ControlStyleChoice("FUTURE", "〈 ◈ 〉", design.controlStyle == "FUTURISTIC", ink, design.accent, Modifier.weight(1f)) {
                    onDesignChange(design.copy(controlStyle = "FUTURISTIC"))
                }
            }
        }

        EditorSection("ФОН", "Выбери основной фон", ink, muted) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                backgrounds.forEach { color ->
                    ColorChoice(color, design.backgroundColor == color) {
                        onDesignChange(design.copy(backgroundColor = color, panelColor = if (color == 0xFFF2F2F2L || color == 0xFFE7E0D5L) 0xFFE0E0E0 else 0xFF202020, themeId = "CUSTOM"))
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
            ValueSlider("ПРОЗРАЧНОСТЬ АКЦЕНТНЫХ ЭЛЕМЕНТОВ", design.controlAlpha, 0.1f, 1f, "${(design.controlAlpha * 100).toInt()}%", ink, design.accent) {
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
private fun ControlStyleChoice(
    title: String,
    preview: String,
    selected: Boolean,
    ink: Color,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else ink.copy(alpha = 0.06f))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(preview, color = accent, fontSize = 15.sp, maxLines = 1)
        Text(title, color = if (selected) accent else ink, fontSize = 8.sp, letterSpacing = 0.5.sp)
        Text(if (selected) "✓ ACTIVE" else "SELECT", color = if (selected) accent else ink.copy(alpha = 0.55f), fontSize = 7.sp)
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
        Slider(
            modifier = Modifier.height(18.dp),
            value = value,
            onValueChange = onChange,
            valueRange = minimum..maximum,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = ink.copy(alpha = 0.18f)
            )
        )
    }
}

@Composable
private fun SettingsSwitch(title: String, checked: Boolean, ink: Color, accent: Color, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = ink, fontSize = 10.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = accent))
    }
}
