package com.aiwave.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val VinylWhite = Color(0xFFF4F4F4)
private val VinylMuted = Color(0xFF888888)
private val VinylPanel = Color(0xFF151515)

@Composable
fun VinylStudioScreen(
    track: Track?,
    selectedArtworkUri: String?,
    onArtworkSelected: (String?) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("iway_player_prefs", android.content.Context.MODE_PRIVATE) }
    var gallery by remember {
        mutableStateOf(
            runCatching {
                val json = org.json.JSONArray(prefs.getString("vinyl_gallery", "[]"))
                List(json.length()) { json.getString(it) }
            }.getOrDefault(emptyList())
        )
    }
    var previewUri by remember(selectedArtworkUri) { mutableStateOf(selectedArtworkUri) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val value = uri.toString()
            if (value !in gallery) {
                gallery = gallery + value
                val json = org.json.JSONArray()
                gallery.forEach { json.put(it) }
                prefs.edit().putString("vinyl_gallery", json.toString()).apply()
            }
            previewUri = value
            onArtworkSelected(value)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹", color = VinylWhite, fontSize = 30.sp, modifier = Modifier.clickable(onClick = onBack).padding(end = 12.dp))
            Column(Modifier.weight(1f)) {
                Text("VINYL STUDIO", color = VinylWhite, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("СОЗДАЙ СВОЮ ПЛАСТИНКУ", color = VinylMuted, fontSize = 9.sp, letterSpacing = 2.sp)
            }
            Text("iWΛY", color = VinylWhite, fontSize = 15.sp, letterSpacing = 2.sp)
        }

        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            VinylRecord(
                artworkUri = previewUri,
                isPlaying = false,
                modifier = Modifier.fillMaxWidth(0.82f).aspectRatio(1f)
            )
        }

        Text(if (track != null) "ОБЛОЖКА ДЛЯ ТЕКУЩЕГО ТРЕКА" else "ТВОЯ КОЛЛЕКЦИЯ ОБЛОЖЕК", color = VinylWhite, fontSize = 11.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        Text(track?.let { it.title + " · " + it.artist } ?: "Выбери изображение — оно сохранится в твоей папке винила.", color = VinylMuted, fontSize = 10.sp, maxLines = 2)
        Spacer(Modifier.height(12.dp))

        Button(
            onClick = { imagePicker.launch(arrayOf("image/*")) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = VinylWhite, contentColor = Color.Black),
            shape = RoundedCornerShape(9.dp)
        ) {
            Text("+ ДОБАВИТЬ СВОЁ ИЗОБРАЖЕНИЕ", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))
        Text("МОИ ОБЛОЖКИ · ${gallery.size}", color = VinylMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(8.dp))
        if (gallery.isEmpty()) {
            Text("Здесь появятся картинки, которые ты добавишь с телефона.", color = VinylMuted, fontSize = 10.sp)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 6.dp)) {
                items(gallery) { item ->
                    VinylGalleryThumbnail(
                        uri = item,
                        selected = previewUri == item,
                        onClick = {
                            previewUri = item
                            onArtworkSelected(item)
                        }
                    )
                }
            }
        }
        TextButton(
            onClick = {
                previewUri = null
                onArtworkSelected(null)
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("СБРОСИТЬ ДЛЯ ТРЕКА", color = VinylMuted, fontSize = 9.sp)
        }
    }
}

@Composable
private fun VinylGalleryThumbnail(uri: String, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }
    }
    Box(
        Modifier.size(66.dp).clip(RoundedCornerShape(8.dp))
            .border(if (selected) 2.dp else 1.dp, if (selected) VinylWhite else Color(0xFF333333), RoundedCornerShape(8.dp))
            .background(VinylPanel).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        bitmap?.let { Image(it.asImageBitmap(), contentDescription = "Обложка винила", modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
            ?: Text("♫", color = VinylMuted)
    }
}

@Composable
fun VinylRecord(
    artworkUri: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    embeddedArtwork: Bitmap? = null,
    artworkAlpha: Float = 1f
) {
    val context = LocalContext.current
    var customBitmap by remember(artworkUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(artworkUri) {
        customBitmap = if (artworkUri.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { BitmapFactory.decodeStream(it) } }.getOrNull()
        }
    }
    var rotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            rotation = (rotation + 0.45f) % 360f
            delay(16)
        }
    }
    val artwork = customBitmap ?: embeddedArtwork

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF333333), Color(0xFF090909), Color.Black)))
                .graphicsLayerCompat(rotation)
        ) {
            if (artwork != null) {
                Image(
                    bitmap = artwork.asImageBitmap(),
                    contentDescription = "Обложка виниловой пластинки",
                    modifier = Modifier.fillMaxSize().clip(CircleShape).graphicsLayer { alpha = artworkAlpha },
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            } else {
                Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF242424), Color(0xFF090909), Color.Black))), contentAlignment = Alignment.Center) {
                    Text("iWΛY", color = VinylWhite.copy(alpha = 0.52f), fontSize = 26.sp, letterSpacing = 3.sp)
                }
            }
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                for (i in 1..26) {
                    val r = radius * (0.25f + i * 0.027f)
                    drawCircle(Color.Black.copy(alpha = 0.22f), radius = r, style = Stroke(width = 1.1.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = 0.13f), radius = r - 1.2.dp.toPx(), style = Stroke(width = 0.55.dp.toPx()))
                }
                drawCircle(Color.Black.copy(alpha = 0.18f), radius = radius * 0.97f, style = Stroke(width = 2.dp.toPx()))
            }
            Box(Modifier.fillMaxSize().background(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.12f), Color.Transparent, Color.White.copy(alpha = 0.04f), Color.Transparent))).clip(CircleShape))
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension * 0.405f
                drawArc(
                    brush = Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.38f), Color.White.copy(alpha = 0.04f), Color.Transparent)),
                    startAngle = rotation - 15f,
                    sweepAngle = 28f,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(center.x - r, center.y - r),
                    size = androidx.compose.ui.geometry.Size(r * 2f, r * 2f),
                    style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                )
                drawCircle(Color.Black.copy(alpha = 0.72f), radius = size.minDimension * 0.018f)
                drawCircle(Color.White.copy(alpha = 0.38f), radius = size.minDimension * 0.024f, style = Stroke(width = 0.7.dp.toPx()))
            }
        }
        Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape))
    }
}

private fun Modifier.graphicsLayerCompat(rotation: Float): Modifier =
    this.then(Modifier.graphicsLayer(rotationZ = rotation))
