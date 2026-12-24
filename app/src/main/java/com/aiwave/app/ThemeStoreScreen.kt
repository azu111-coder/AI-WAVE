package com.aiwave.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
    onApplyTheme: (PlayerDesign) -> Unit
) {
    val ink = Color.White
    val muted = ink.copy(alpha = 0.58f)

    Column(
        Modifier.fillMaxSize()
            .background(design.backgroundBrush)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("THEME STORE", color = ink, fontSize = 25.sp, letterSpacing = 2.sp)
            Text("КОЛЛЕКЦИЯ ОФОРМЛЕНИЙ iWAY", color = muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
        }

        Text(
            "Выбери атмосферу приложения. Тема применяется сразу, а тонкие настройки можно изменить в STUDIO.",
            color = muted,
            fontSize = 11.sp
        )

        ThemePackCatalog.all.forEach { pack ->
            val active = design.themeId == pack.id
            val accent = Color(pack.design.accentColor)
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(pack.design.backgroundBrush)
                    .clickable {
                        onApplyTheme(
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(pack.title, color = Color.White, fontSize = 15.sp, letterSpacing = 1.4.sp)
                        Text(pack.subtitle, color = Color.White.copy(alpha = 0.65f), fontSize = 10.sp)
                    }
                    Text(
                        if (active) "✓ ACTIVE" else "APPLY  →",
                        color = accent,
                        fontSize = 9.sp,
                        letterSpacing = 1.sp
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.22f)).padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(pack.design.backgroundColor, pack.design.panelColor, pack.design.accentColor).forEach { swatch ->
                        Box(
                            Modifier.weight(1f).height(34.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(swatch))
                        )
                    }
                    Box(
                        Modifier.weight(1.3f).height(34.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(pack.design.panel)
                            .padding(5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("iWΛY  ▶", color = accent, fontSize = 10.sp, letterSpacing = 1.sp)
                    }
                }
            }
        }

        Text(
            "БОЛЬШЕ КОЛЛЕКЦИЙ ПОЯВИТСЯ В БУДУЩИХ ОБНОВЛЕНИЯХ",
            color = muted,
            fontSize = 9.sp,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(18.dp))
    }
}
