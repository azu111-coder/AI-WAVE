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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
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

@Composable
fun iWayApp(incomingUri: Uri?) {
    val context = androidx.compose.ui.platform.LocalContext.current

    val tracks = remember { mutableStateListOf<Track>() }

    var selectedTrack by remember { mutableStateOf<Track?>(null) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var showFullPlayer by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    fun addTrack(uri: Uri) {
        if (tracks.any { it.uri == uri }) return

        val name = runCatching {
            var fileName = "Без названия"

            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val column = cursor.getColumnIndex(
                        OpenableColumns.DISPLAY_NAME
                    )
                    if (column >= 0) {
                        fileName = cursor.getString(column)
                    }
                }
            }

            fileName.substringBeforeLast(".")
        }.getOrDefault("Новый трек")

        tracks.add(
            Track(
                title = name,
                artist = "Локальная музыка",
                uri = uri
            )
        )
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

    DisposableEffect(context) {
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )

        val future = MediaController.Builder(context, token).buildAsync()

        future.addListener(
            {
                controller = runCatching {
                    future.get()
                }.getOrNull()
            },
            ContextCompat.getMainExecutor(context)
        )

        onDispose {
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    LaunchedEffect(controller) {
        while (controller != null) {
            val player = controller

            if (player != null) {
                isPlaying = player.isPlaying
                currentPosition = player.currentPosition.coerceAtLeast(0L)
                duration = player.duration.coerceAtLeast(0L)
            }

            delay(500)
        }
    }

    fun playTrack(track: Track) {
        val player = controller

        if (player == null) {
            Toast.makeText(
                context,
                "Плеер подключается. Попробуй ещё раз.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        runCatching {
            selectedTrack = track
            player.setMediaItem(MediaItem.fromUri(track.uri))
            player.prepare()
            player.play()
            isPlaying = true
        }.onFailure {
            Toast.makeText(
                context,
                "Не удалось запустить эту песню",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun togglePlayback() {
        val player = controller ?: return

        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }

        isPlaying = player.isPlaying
    }

    fun playNext() {
        if (tracks.isEmpty()) return

        val index = tracks.indexOfFirst {
            it.uri == selectedTrack?.uri
        }

        val nextIndex = if (index < 0 || index == tracks.lastIndex) {
            0
        } else {
            index + 1
        }

        playTrack(tracks[nextIndex])
    }

    fun playPrevious() {
        if (tracks.isEmpty()) return

        val index = tracks.indexOfFirst {
            it.uri == selectedTrack?.uri
        }

        val previousIndex = if (index <= 0) {
            tracks.lastIndex
        } else {
            index - 1
        }

        playTrack(tracks[previousIndex])
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = White,
            onPrimary = Black,
            background = Black,
            surface = DarkGray,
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
                    currentPosition = currentPosition,
                    duration = duration,
                    onBack = { showFullPlayer = false },
                    onPlayPause = { togglePlayback() },
                    onNext = { playNext() },
                    onPrevious = { playPrevious() },
                    onSeek = { position ->
                        controller?.seekTo(position)
                    }
                )
            } else {
                MainScreen(
                    tracks = tracks,
                    selectedTrack = selectedTrack,
                    isPlaying = isPlaying,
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
@Composable
fun MainScreen(
    tracks: List<Track>,
    selectedTrack: Track?,
    isPlaying: Boolean,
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
        Spacer(modifier = Modifier.height(28.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "iWay",
                    color = White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1).sp
                )

                Text(
                    text = "MUSIC YOUR WAY",
                    color = MidGray,
                    fontSize = 10.sp,
                    letterSpacing = 3.sp
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = onAddTrack,
                colors = ButtonDefaults.buttonColors(
                    containerColor = White,
                    contentColor = Black
                ),
                shape = CircleShape,
                contentPadding = PaddingValues(
                    horizontal = 18.dp,
                    vertical = 10.dp
                )
            ) {
                Text(
                    text = "+ ADD",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        WallpaperCard()

        Spacer(modifier = Modifier.height(26.dp))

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

        BasicTextField(
            value = searchText,
            onValueChange = { searchText = it },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Panel)
                .padding(16.dp),
            singleLine = true,
            textStyle = TextStyle(
                color = White,
                fontSize = 15.sp
            ),
            decorationBox = { innerTextField ->
                Box {
                    if (searchText.isEmpty()) {
                        Text(
                            text = "Поиск музыки...",
                            color = MidGray,
                            fontSize = 15.sp
                        )
                    }
                    innerTextField()
                }
            }
        )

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
                    Text(
                        text = "♫",
                        color = LightGray,
                        fontSize = 54.sp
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

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = onAddTrack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = White,
                            contentColor = Black
                        )
                    ) {
                        Text("Добавить музыку")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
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
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DarkGray),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "♫",
                        color = White,
                        fontSize = 25.sp
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = selectedTrack.title,
                        color = White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = selectedTrack.artist,
                        color = MidGray,
                        fontSize = 11.sp
                    )
                }

                TextButton(onClick = onPlayPause) {
                    Text(
                        text = if (isPlaying) "Ⅱ" else "▶",
                        color = White,
                        fontSize = 22.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
fun WallpaperCard() {
    var wallpaperIndex by remember {
        mutableIntStateOf(0)
    }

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
                Brush.linearGradient(
                    colors = wallpapers[wallpaperIndex]
                )
            )
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.align(Alignment.BottomStart)
        ) {
            Text(
                text = "YOUR SOUND.",
                color = White,
                fontSize = 24.sp,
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

        Text(
            text = "♫",
            color = White,
            fontSize = 42.sp,
            modifier = Modifier.align(Alignment.TopEnd)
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
            .background(
                if (isSelected) Panel else Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 11.dp),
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
            Text(
                text = "♫",
                color = LightGray,
                fontSize = 22.sp
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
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
            Text(
                text = "♫",
                color = White,
                fontSize = 22.sp
            )
        }
    }
}
@Composable
fun FullPlayerScreen(
    track: Track,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit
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
            TextButton(onClick = onBack) {
                Text(
                    text = "↓",
                    color = White,
                    fontSize = 28.sp
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "iWay",
                color = White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.weight(1f))

            Spacer(modifier = Modifier.width(48.dp))
        }

        Spacer(modifier = Modifier.weight(1f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF111111),
                            Color(0xFF555555),
                            Color(0xFF151515)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "♫",
                color = White,
                fontSize = 110.sp
            )
        }

        Spacer(modifier = Modifier.height(38.dp))

        Text(
            text = track.title,
            color = White,
            fontSize = 22.sp,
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

        Spacer(modifier = Modifier.height(30.dp))

        Slider(
            value = if (duration > 0) {
                currentPosition.toFloat().coerceIn(
                    0f,
                    duration.toFloat()
                )
            } else {
                0f
            },
            onValueChange = { onSeek(it.toLong()) },
            valueRange = 0f..(duration.coerceAtLeast(1L).toFloat()),
            colors = SliderDefaults.colors(
                thumbColor = White,
                activeTrackColor = White,
                inactiveTrackColor = Panel
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatTime(currentPosition),
                color = MidGray,
                fontSize = 11.sp
            )

            Text(
                text = formatTime(duration),
                color = MidGray,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(26.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onPrevious) {
                Text("◀|", color = White, fontSize = 25.sp)
            }

            Button(
                onClick = onPlayPause,
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = White,
                    contentColor = Black
                ),
                contentPadding = PaddingValues(0.dp)
            ) {
                Text(
                    text = if (isPlaying) "Ⅱ" else "▶",
                    fontSize = 30.sp
                )
            }

            TextButton(onClick = onNext) {
                Text("|▶", color = White, fontSize = 25.sp)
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

fun formatTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60

    return "%d:%02d".format(minutes, seconds)
}
