Kotlin

package com.aiwave.app

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay

private val Black = Color(0xFF080808)
private val DarkGray = Color(0xFF171717)
private val Panel = Color(0xFF222222)
private val MidGray = Color(0xFF777777)
private val LightGray = Color(0xFFBDBDBD)
private val White = Color(0xFFF5F5F5)

data class Track(
    val title: String,
    val artist: String,
    val uri: Uri
)

class MainActivity : ComponentActivity() {

    private var incomingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        incomingUri = intent?.data

        setContent {
            iWayApp(incomingUri)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingUri = intent.data
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun iWayApp(incomingUri: Uri?) {

    val context = androidx.compose.ui.platform.LocalContext.current

    val tracks = remember { mutableStateListOf<Track>() }

    var selectedTrack by remember { mutableStateOf<Track?>(null) }
    var activePlayer by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var showFullPlayer by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(0) }

    fun addTrack(uri: Uri) {
        val name = runCatching {
            var result = "Без названия"
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) result = cursor.getString(index)
                }
            }
            result.substringBeforeLast(".")
        }.getOrDefault("Новый трек")

        if (tracks.none { it.uri == uri }) {
            tracks.add(
                Track(
                    title = name,
                    artist = "Локальная музыка",
                    uri = uri
                )
            )
        }
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            addTrack(uri)
        }
    }

    LaunchedEffect(incomingUri) {
        incomingUri?.let { addTrack(it) }
    }

    DisposableEffect(Unit) {
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )

        val future = MediaController.Builder(context, token).buildAsync()

        future.addListener(
            {
                runCatching {
                    val controller = future.get()
                    activePlayer = controller

                    controller.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(playing: Boolean) {
                            isPlaying = playing
                        }
                    })

                    isPlaying = controller.isPlaying
                }
            },
            ContextCompat.getMainExecutor(context)
        )

        onDispose {
            MediaController.releaseFuture(future)
            activePlayer = null
        }
    }

    fun playTrack(track: Track) {
        val controller = activePlayer

        if (controller == null) {
            Toast.makeText(
                context,
                "Плеер ещё подключается. Попробуй через секунду.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        selectedTrack = track

        runCatching {
            controller.setMediaItem(MediaItem.fromUri(track.uri))
            controller.prepare()
            controller.play()
            isPlaying = true
        }.onFailure {
            Toast.makeText(
                context,
                "Не удалось запустить трек",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun togglePlayback() {
        val controller = activePlayer ?: return

        if (controller.isPlaying) {
            controller.pause()
        } else {
            controller.play()
        }

        isPlaying = controller.isPlaying
    }

    fun playNext() {
        if (tracks.isEmpty()) return

        val currentIndex = tracks.indexOf(selectedTrack)
        val nextIndex = if (currentIndex < 0 || currentIndex == tracks.lastIndex) {
            0
        } else {
            currentIndex + 1
        }

        playTrack(tracks[nextIndex])
    }

    fun playPrevious() {
        if (tracks.isEmpty()) return

        val currentIndex = tracks.indexOf(selectedTrack)
        val previousIndex = if (currentIndex <= 0) {
            tracks.lastIndex
        } else {
            currentIndex - 1
        }

        playTrack(tracks[previousIndex])
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Black,
            surface = DarkGray,
            primary = White,
            onPrimary = Black,
            onBackground = White,
            onSurface = White
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Black
        ) {
            if (showFullPlayer && selectedTrack != null) {
                FullPlayerScreen(
                    track = selectedTrack!!,
                    isPlaying = isPlaying,
                    onBack = { showFullPlayer = false },
                    onPlayPause = { togglePlayback() },
                    onNext = { playNext() },
                    onPrevious = { playPrevious() }
                )
            } else {
                MainScreen(
                    tracks = tracks,
                    selectedTrack = selectedTrack,
                    isPlaying = isPlaying,
                    selectedTab = selectedTab,
                    onTabChange = { selectedTab = it },
                    onAddTrack = {
                        audioPicker.launch(arrayOf("audio/*"))
                    },
                    onPlayTrack = { playTrack(it) },
                    onPlayPause = { togglePlayback() },
                    onOpenPlayer = {
                        if (selectedTrack != null) {
                            showFullPlayer = true
                        }
                    }
                )
            }
        }
    }
}
Kotlin

@Composable
fun MainScreen(
    tracks: List<Track>,
    selectedTrack: Track?,
    isPlaying: Boolean,
    selectedTab: Int,
    onTabChange: (Int) -> Unit,
    onAddTrack: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayPause: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    var searchText by remember { mutableStateOf("") }

    val filteredTracks = tracks.filter {
        it.title.contains(searchText, ignoreCase = true) ||
        it.artist.contains(searchText, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Black)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "iWay",
                    color = White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp
                )

                Text(
                    text = "MUSIC YOUR WAY",
                    color = MidGray,
                    fontSize = 9.sp,
                    letterSpacing = 3.sp
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(onClick = onAddTrack) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Добавить музыку",
                    tint = White
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        WallpaperCard()

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Медиатека",
                color = White,
                fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "${tracks.size} треков",
                color = MidGray,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Panel)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MidGray
            )

            Spacer(modifier = Modifier.width(10.dp))

            BasicTextField(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = White,
                    fontSize = 14.sp
                ),
                decorationBox = { innerTextField ->
                    Box {
                        if (searchText.isEmpty()) {
                            Text(
                                "Поиск музыки",
                                color = MidGray,
                                fontSize = 14.sp
                            )
                        }
                        innerTextField()
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filteredTracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = MidGray,
                        modifier = Modifier.size(48.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (tracks.isEmpty()) {
                            "Твоя музыка появится здесь"
                        } else {
                            "Ничего не найдено"
                        },
                        color = MidGray,
                        fontSize = 14.sp
                    )

                    if (tracks.isEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = onAddTrack,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = White,
                                contentColor = Black
                            )
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Добавить музыку")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(filteredTracks) { index, track ->
                    TrackRow(
                        track = track,
                        number = index + 1,
                        isSelected = selectedTrack?.uri == track.uri,
                        onClick = { onPlayTrack(track) }
                    )
                }
            }
        }

        if (selectedTrack != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Panel)
                    .clickable { onOpenPlayer() }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DarkGray),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = White
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        selectedTrack.title,
                        color = White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        selectedTrack.artist,
                        color = MidGray,
                        fontSize = 11.sp
                    )
                }

                IconButton(onClick = onPlayPause) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause
                        else Icons.Default.PlayArrow,
                        contentDescription = "Воспроизведение",
                        tint = White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            NavigationItem(
                icon = Icons.Default.Home,
                label = "Главная",
                selected = selectedTab == 0,
                onClick = { onTabChange(0) }
            )

            NavigationItem(
                icon = Icons.Default.LibraryMusic,
                label = "Музыка",
                selected = selectedTab == 1,
                onClick = { onTabChange(1) }
            )

            NavigationItem(
                icon = Icons.Default.Person,
                label = "Профиль",
                selected = selectedTab == 2,
                onClick = { onTabChange(2) }
            )
        }
    }
}

@Composable
fun NavigationItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) White else MidGray,
            modifier = Modifier.size(22.dp)
        )

        Text(
            text = label,
            color = if (selected) White else MidGray,
            fontSize = 10.sp
        )
    }
}

@Composable
fun WallpaperCard() {
    var wallpaperIndex by remember { mutableIntStateOf(0) }

    val wallpapers = listOf(
        listOf(Color(0xFF080808), Color(0xFF454545)),
        listOf(Color(0xFF171717), Color(0xFF666666)),
        listOf(Color(0xFF050505), Color(0xFF292929)),
        listOf(Color(0xFF252525), Color(0xFF777777)),
        listOf(Color(0xFF101010), Color(0xFF555555))
    )

    LaunchedEffect(Unit) {
        while (true) {
            delay(7000)
            wallpaperIndex = (wallpaperIndex + 1) % wallpapers.size
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(155.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(wallpapers[wallpaperIndex])
            )
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.BottomStart)
        ) {
            Text(
                text = "YOUR SOUND.",
                color = White,
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )

            Text(
                text = "YOUR WORLD.",
                color = LightGray,
                fontSize = 13.sp,
                letterSpacing = 3.sp
            )
        }

        Icon(
            imageVector = Icons.Default.GraphicEq,
            contentDescription = null,
            tint = White.copy(alpha = 0.8f),
            modifier = Modifier
                .size(38.dp)
                .align(Alignment.TopEnd)
        )
    }
}

@Composable
fun TrackRow(
    track: Track,
    number: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .background(
                if (isSelected) Panel else Color.Transparent
            )
            .padding(vertical = 11.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = number.toString().padStart(2, '0'),
            color = MidGray,
            fontSize = 11.sp,
            modifier = Modifier.width(32.dp)
        )

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DarkGray),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                tint = if (isSelected) White else LightGray
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = track.artist,
                color = MidGray,
                fontSize = 11.sp
            )
        }

        if (isSelected) {
            Icon(
                Icons.Default.GraphicEq,
                contentDescription = "Сейчас играет",
                tint = White,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
Kotlin

@Composable
fun FullPlayerScreen(
    track: Track,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Black)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = "Назад",
                    tint = White,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "iWay",
                color = White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.weight(1f))

            IconButton(onClick = {}) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Меню",
                    tint = White
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF111111),
                            Color(0xFF555555),
                            Color(0xFF151515)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = null,
                tint = White,
                modifier = Modifier.size(110.dp)
            )
        }

        Spacer(modifier = Modifier.height(42.dp))

        Text(
            text = track.title,
            color = White,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = track.artist,
            color = MidGray,
            fontSize = 14.sp
        )

        Spacer(modifier = Modifier.height(32.dp))

        WaveVisualizer(isPlaying = isPlaying)

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious) {
                Icon(
                    Icons.Default.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    tint = White,
                    modifier = Modifier.size(38.dp)
                )
            }

            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(White)
            ) {
                Icon(
                    if (isPlaying) Icons.Default.Pause
                    else Icons.Default.PlayArrow,
                    contentDescription = "Воспроизведение",
                    tint = Black,
                    modifier = Modifier.size(42.dp)
                )
            }

            IconButton(onClick = onNext) {
                Icon(
                    Icons.Default.SkipNext,
                    contentDescription = "Следующий трек",
                    tint = White,
                    modifier = Modifier.size(38.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = "MUSIC YOUR WAY",
            color = MidGray,
            fontSize = 10.sp,
            letterSpacing = 4.sp
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable

@Composable
fun WaveVisualizer(isPlaying: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(55.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(31) { index ->
            val barHeight = if (isPlaying) {
                (12 + (index * 17 % 36)).dp
            } else {
                8.dp
            }

            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(3.dp)
                    .height(barHeight)
                    .clip(RoundedCornerShape(4.dp))
                    .background(LightGray)
            )
        }
    }
}
 {
    val animatedValues = remember {
        List(31) { index ->
            Animatable(
                0.15f + (index % 5) * 0.08f
            )
        }
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                animatedValues.forEachIndexed { index, value ->
                    value.animateTo(
                        targetValue = 0.15f + kotlin.random.Random.nextFloat() * 0.85f,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = 250 + (index % 5) * 60
                        )
                    )
                }
            }
        } else {
            animatedValues.forEach {
                it.animateTo(
                    0.15f,
                    animationSpec = androidx.compose.animation.core.tween(300)
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(55.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        animatedValues.forEach { value ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(3.dp)
                    .fillMaxHeight(value.value)
                    .clip(RoundedCornerShape(4.dp))
                    .background(LightGray)
            )
        }
    }
}

fun formatTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60

    return "%d:%02d".format(minutes, seconds)
}
