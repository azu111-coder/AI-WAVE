package com.aiwave.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF080B16)
private val Panel = Color(0xFF141A2B)
private val Purple = Color(0xFF8B5CF6)
private val Blue = Color(0xFF38BDF8)
private val Muted = Color(0xFF9AA4BD)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AIWaveApp() }
    }
}

private data class Track(val title: String, val artist: String, val tag: String)

private val demoTracks = listOf(
    Track("Midnight Signals", "Nova Drift", "ELECTRONIC"),
    Track("Blue Horizon", "Echo Garden", "AMBIENT"),
    Track("Neon Rain", "Kairo", "SYNTHWAVE"),
    Track("Beyond the Silence", "Luma", "DOWNTEMPO")
)

@Composable
private fun AIWaveApp() {
    var tab by remember { mutableStateOf("Главная") }
    var selectedTrack by remember { mutableStateOf(demoTracks.first()) }
    var isPlaying by remember { mutableStateOf(false) }
    var fullPlayer by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Night,
            surface = Panel,
            primary = Purple,
            secondary = Blue
        )
    ) {
        Box(Modifier.fillMaxSize().background(Night)) {
            Column(Modifier.fillMaxSize()) {
                Header()
                when (tab) {
                    "Главная" -> HomeScreen(
                        onChoose = { selectedTrack = it; fullPlayer = true },
                        onExplore = { tab = "Обзор" }
                    )
                    "Обзор" -> BrowseScreen(onChoose = { selectedTrack = it; fullPlayer = true })
                    "Поиск" -> SearchScreen(query, { query = it }, { selectedTrack = it; fullPlayer = true })
                    "Медиатека" -> SimpleScreen("Твоя медиатека", "Здесь появятся сохранённые треки и плейлисты.")
                    else -> SimpleScreen("Профиль", "Твой музыкальный профиль появится здесь.")
                }
                Spacer(Modifier.weight(1f))
                MiniPlayer(selectedTrack, isPlaying, { isPlaying = !isPlaying }) { fullPlayer = true }
                BottomNav(tab) { tab = it }
            }
            if (fullPlayer) {
                PlayerScreen(
                    track = selectedTrack,
                    playing = isPlaying,
                    onPlay = { isPlaying = !isPlaying },
                    onClose = { fullPlayer = false },
                    onNext = {
                        val index = demoTracks.indexOf(selectedTrack)
                        selectedTrack = demoTracks[(index + 1) % demoTracks.size]
                    }
                )
            }
        }
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).background(
                Brush.linearGradient(listOf(Purple, Blue)), RoundedCornerShape(14.dp)
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.GraphicEq, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column {
            Text("AI WAVE", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
            Text("MUSIC WITHOUT BORDERS", color = Muted, fontSize = 8.sp, letterSpacing = 1.5.sp)
        }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Default.AccountCircle, "Профиль", tint = Muted, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun HomeScreen(onChoose: (Track) -> Unit, onExplore: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("ТВОЯ ВОЛНА. ТВОЯ МУЗЫКА.", color = Blue, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Text("Открывай новые\nзвуки.", color = Color.White, fontSize = 31.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
                Text("Музыка от авторов со всего мира.", color = Muted, fontSize = 13.sp)
            }
        }
        item {
            Box(
                Modifier.fillMaxWidth().height(150.dp).background(
                    Brush.linearGradient(listOf(Color(0xFF29205B), Color(0xFF123C62), Color(0xFF151A31))),
                    RoundedCornerShape(22.dp)
                ).padding(18.dp)
            ) {
                Column(Modifier.align(Alignment.CenterStart)) {
                    Text("AI WAVE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Text("Найди своё\nзвучание", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Слушай. Открывай. Делись.", color = Color(0xFFD4D9F5), fontSize = 11.sp)
                }
                Icon(Icons.Default.GraphicEq, null, tint = Color(0x668B5CF6), modifier = Modifier.align(Alignment.CenterEnd).size(105.dp))
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Подборка для знакомства", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("Смотреть всё", color = Blue, fontSize = 11.sp, modifier = Modifier.clickable { onExplore() })
            }
        }
        items(demoTracks) { track -> TrackRow(track, onClick = { onChoose(track) }) }
        item { Text("Это демонстрационные карточки. Каталог реальной музыки подключим отдельно.", color = Muted, fontSize = 10.sp) }
    }
}

@Composable
private fun BrowseScreen(onChoose: (Track) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Обзор", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold) }
        item { Text("Выбирай настроение и направление.", color = Muted, fontSize = 13.sp) }
        items(demoTracks) { TrackRow(it) { onChoose(it) } }
    }
}

@Composable
private fun SearchScreen(query: String, onQuery: (String) -> Unit, onChoose: (Track) -> Unit) {
    val filtered = demoTracks.filter { (it.title + it.artist + it.tag).contains(query, ignoreCase = true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Text("Поиск", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 14.dp))
        OutlinedTextField(
            value = query, onValueChange = onQuery, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Трек или автор…", color = Muted) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Purple, unfocusedBorderColor = Panel,
                cursorColor = Blue
            )
        )
        Spacer(Modifier.height(15.dp))
        filtered.forEach { TrackRow(it) { onChoose(it) } }
        if (filtered.isEmpty()) Text("Ничего не найдено", color = Muted, modifier = Modifier.padding(top = 20.dp))
    }
}

@Composable
private fun SimpleScreen(title: String, description: String) {
    Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(description, color = Muted, fontSize = 14.sp)
    }
}

@Composable
private fun TrackRow(track: Track, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(54.dp).background(
                Brush.linearGradient(listOf(Purple.copy(alpha = .8f), Blue.copy(alpha = .65f))),
                RoundedCornerShape(13.dp)
            ),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = Muted, fontSize = 12.sp)
            Text(track.tag, color = Blue, fontSize = 8.sp, letterSpacing = 1.sp)
        }
        Icon(Icons.Default.PlayCircle, null, tint = Purple, modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun MiniPlayer(track: Track, playing: Boolean, onPlay: () -> Unit, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
            .background(Panel, RoundedCornerShape(15.dp)).clickable { onOpen() }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(39.dp).background(Brush.linearGradient(listOf(Purple, Blue)), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, null, tint = Color.White)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(track.artist, color = Muted, fontSize = 10.sp)
        }
        IconButton(onClick = onPlay) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White)
        }
        Icon(Icons.Default.SkipNext, null, tint = Muted, modifier = Modifier.size(25.dp))
    }
}

@Composable
private fun BottomNav(selected: String, onSelect: (String) -> Unit) {
    val items = listOf(
        "Главная" to Icons.Default.Home,
        "Обзор" to Icons.Default.Explore,
        "Поиск" to Icons.Default.Search,
        "Медиатека" to Icons.Default.LibraryMusic,
        "Профиль" to Icons.Default.Person
    )
    NavigationBar(containerColor = Color(0xFF0D1220), contentColor = Muted) {
        items.forEach { (name, icon) ->
            NavigationBarItem(
                selected = selected == name,
                onClick = { onSelect(name) },
                icon = { Icon(icon, contentDescription = name) },
                label = { Text(name, fontSize = 9.sp, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Blue,
                    selectedTextColor = Blue,
                    indicatorColor = Purple.copy(alpha = .18f),
                    unselectedIconColor = Muted,
                    unselectedTextColor = Muted
                )
            )
        }
    }
}

@Composable
private fun PlayerScreen(
    track: Track,
    playing: Boolean,
    onPlay: () -> Unit,
    onClose: () -> Unit,
    onNext: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF17123A), Night, Night))
        ).padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, "Закрыть", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            Text("СЕЙЧАС ИГРАЕТ", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {}) { Icon(Icons.Default.MoreHoriz, "Ещё", tint = Color.White) }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f)
                .background(Brush.linearGradient(listOf(Color(0xFF452B91), Color(0xFF17658A), Color(0xFF101A38))), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.GraphicEq, null, tint = Color.White.copy(alpha = .85f), modifier = Modifier.size(130.dp))
        }
        Spacer(Modifier.height(30.dp))
        Text(track.title, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(track.artist, color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(24.dp))
        Slider(value = 0f, onValueChange = {}, enabled = false, colors = SliderDefaults.colors(thumbColor = Blue, activeTrackColor = Purple, inactiveTrackColor = Panel))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("0:00", color = Muted, fontSize = 10.sp)
            Text("—:—", color = Muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            IconButton(onClick = {}) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
            IconButton(
                onClick = onPlay,
                modifier = Modifier.size(68.dp).background(Brush.linearGradient(listOf(Purple, Blue)), CircleShape)
            ) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
            IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
        }
        Spacer(Modifier.weight(1f))
        Text("ДЕМОВЕРСИЯ · АУДИОКАТАЛОГ БУДЕТ ПОДКЛЮЧЁН ПОЗЖЕ", color = Muted, fontSize = 8.sp, letterSpacing = .7.sp)
        Spacer(Modifier.height(12.dp))
    }
}
