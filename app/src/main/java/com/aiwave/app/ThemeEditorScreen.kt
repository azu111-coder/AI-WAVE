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
                Text("DESIGN STUDIO", color = ink, fontSize = 25.sp, letterSpacing = 2.sp)
                Text("BUILD YOUR OWN iWAY", color = muted, fontSize = 9.sp, letterSpacing = 2.sp)
            }
            TextButton(onClick = onReset) { Text("RESET", color = design.accent) }
        }

        EditorSection("START WITH A STYLE", "Choose a base, then customize every setting", ink, muted) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onDesignChange(PlayerDesign()) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF000000), contentColor = Color.White)) { Text("iWAY ORIGINAL") }
                Button(onClick = { onDesignChange(design.copy(backgroundColor = 0xFFF2F3F5, panelColor = 0xFFFFFFFF, accentColor = 0xFF111827, textScale = 1f, controlScale = 1f, visualizerScale = 1f, cornerRadius = 30f, pixelFont = false)) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE7E9ED), contentColor = Color(0xFF111827))) { Text("PURE") }
                Button(onClick = { onDesignChange(design.copy(backgroundColor = 0xFF080B14, panelColor = 0xFF151B2B, accentColor = 0xFF39F58A, textScale = 1f, controlScale = 1.08f, visualizerScale = 1.15f, cornerRadius = 16f, pixelFont = true)) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF151B2B), contentColor = Color(0xFF39F58A))) { Text("NEON") }
            }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(design.cornerRadius.dp)).background(design.panel).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("LIVE PREVIEW", color = muted, fontSize = 9.sp, letterSpacing = 2.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size((54 * design.controlScale).dp).clip(RoundedCornerShape((design.cornerRadius * 0.7f).dp)).background(design.accent), contentAlignment = Alignment.Center) {
                    Text("▶", color = design.background, fontSize = (20 * design.controlScale).sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("YOUR TRACK", color = ink, fontSize = (14 * design.textScale).sp)
                    Text("AI MUSIC / iWAY", color = muted, fontSize = (9 * design.textScale).sp)
                }
                Text("•••", color = design.accent, fontSize = 18.sp)
            }
            Box(Modifier.fillMaxWidth().height((5 * design.visualizerScale).dp).clip(CircleShape).background(ink.copy(alpha = 0.12f))) {
                Box(Modifier.fillMaxWidth(0.68f).fillMaxHeight().clip(CircleShape).background(design.accent))
            }
        }

        EditorSection("BACKGROUND", "Choose the base atmosphere", ink, muted) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                backgrounds.forEach { color ->
                    ColorChoice(color, design.backgroundColor == color) {
                        onDesignChange(design.copy(backgroundColor = color, panelColor = if (color == 0xFFF2F2F2L || color == 0xFFE7E0D5L) 0xFFE0E0E0 else 0xFF202020))
                    }
                }
            }
        }

        EditorSection("ACCENT COLOR", "One color can define the whole identity", ink, muted) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                accents.forEach { color -> ColorChoice(color, design.accentColor == color) { onDesignChange(design.copy(accentColor = color)) } }
            }
        }

        EditorSection("TYPOGRAPHY", "Scale the interface text", ink, muted) {
            ValueSlider("TEXT SIZE", design.textScale, 0.8f, 1.4f, "${(design.textScale * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(textScale = it))
            }
            SettingsSwitch("PIXEL TYPOGRAPHY", design.pixelFont, ink, design.accent) {
                onDesignChange(design.copy(pixelFont = it))
            }
        }

        EditorSection("CONTROLS", "Set the size and shape of your player", ink, muted) {
            ValueSlider("BUTTON SIZE", design.controlScale, 0.75f, 1.4f, "${(design.controlScale * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(controlScale = it))
            }
            ValueSlider("CORNER ROUNDING", design.cornerRadius, 0f, 28f, "${design.cornerRadius.toInt()} dp", ink, design.accent) {
                onDesignChange(design.copy(cornerRadius = it))
            }
        }

        EditorSection("VISUAL ENGINE", "Control the visualizer scale", ink, muted) {
            ValueSlider("VISUALIZER SIZE", design.visualizerScale, 0.6f, 1.5f, "${(design.visualizerScale * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(visualizerScale = it))
            }
        }

        EditorSection("TRANSPARENCY", "Tune the opacity of each layer", ink, muted) {
            ValueSlider("PANELS", design.panelAlpha, 0.1f, 1f, "${(design.panelAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(panelAlpha = it))
            }
            ValueSlider("ALBUM ARTWORK", design.artworkAlpha, 0.1f, 1f, "${(design.artworkAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(artworkAlpha = it))
            }
            ValueSlider("CONTROLS", design.controlAlpha, 0.1f, 1f, "${(design.controlAlpha * 100).toInt()}%", ink, design.accent) {
                onDesignChange(design.copy(controlAlpha = it))
            }
        }

        Text("CUSTOM IMAGE BACKGROUNDS, FREE LAYOUT AND SHAREABLE THEMES ARE NEXT IN THE BUILD ROADMAP.", color = muted, fontSize = 9.sp, letterSpacing = 1.sp)
        Spacer(Modifier.height(20.dp))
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
