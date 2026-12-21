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
import androidx.compose.animation.core.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay

private val Night = Color(0xFF080B16)
private val Panel = Color(0xFF141A2B)
private val Purple = Color(0xFF8B5CF6)
private val Blue = Color(0xFF38BDF8)
private val Muted = Color(0xFF9AA4BD)

private data class Track(
    val title: String,
    val artist: String,
    val uri: Uri
)

class MainActivity : ComponentActivity() {

    private var incomingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        incomingUri = getSharedAudio(intent)

        setContent {
            AIWaveApp(incomingUri)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingUri = getSharedAudio(intent)
    }

    private fun getSharedAudio(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null

        return if (android.os.Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(
                Intent.EXTRA_STREAM,
                Uri::class.java
            )
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        } ?: intent.data
    }
}

@Composable
private fun AIWaveApp(sharedUri: Uri?) {

    val context = androidx.compose.ui.platform.LocalContext.current
    val resolver = context.contentResolver

    val tracks = remember {
        mutableStateListOf<Track>()
    }

    var selectedTrack by remember {
        mutableStateOf<Track?>(null)
    }

    var playing by remember {
        mutableStateOf(false)
    }

    var currentTab by remember {
        mutableStateOf("Медиатека")
    }

    var showFullPlayer by remember {
        mutableStateOf(false)
    }

    var player by remember {
        mutableStateOf<MediaController?>(null)
    }

    var currentPosition by remember {
        mutableStateOf(0L)
    }

    var duration by remember {
        mutableStateOf(0L)
    }

    var sliderPosition by remember {
        mutableStateOf(0f)
    }

    var dragging by remember {
        mutableStateOf(false)
    }

    // Подключение фонового плеера
    DisposableEffect(context) {

        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )

        val future = MediaController.Builder(
            context,
            token
        ).buildAsync()

        future.addListener(
            {
                try {
                    player = future.get()
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "Ошибка подключения плеера",
                        Toast.LENGTH_LONG
                    ).show()
                }
            },
            context.mainExecutor
        )

        onDispose {
            MediaController.releaseFuture(future)
        }
    }

    // Отслеживание воспроизведения
    DisposableEffect(player) {

        val activePlayer = player

        val listener = object : Player.Listener {

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }
        }

        activePlayer?.addListener(listener)

        onDispose {
            activePlayer?.removeListener(listener)
        }
    }

    // Обновление времени и прогресса
    LaunchedEffect(player, playing) {

        while (true) {

            val activePlayer = player

            if (activePlayer != null) {

                currentPosition = activePlayer.currentPosition

                val playerDuration = activePlayer.duration

                duration = if (playerDuration > 0) {
                    playerDuration
                } else {
                    0L
                }

                if (!dragging && duration > 0) {
                    sliderPosition =
                        (currentPosition.toFloat() / duration)
                            .coerceIn(0f, 1f)
                }
            }

            delay(500)
        }
    }

    // Добавление музыкального файла
    fun addTrack(uri: Uri) {

        if (tracks.any { it.uri == uri }) return

        try {
            resolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }

        val name = resolver.query(
            uri,
            null,
            null,
            null,
            null
        )?.use {

            val column = it.getColumnIndex(
                OpenableColumns.DISPLAY_NAME
            )

            if (it.moveToFirst() && column >= 0) {
                it.getString(column)
            } else {
                null
            }

        } ?: "Новый трек"

        val track = Track(
            title = name.substringBeforeLast("."),
            artist = "Моя музыка",
            uri = uri
        )

        tracks.add(track)
        selectedTrack = track
        currentTab = "Медиатека"

        Toast.makeText(
            context,
            "Трек добавлен в AI WAVE",
            Toast.LENGTH_SHORT
        ).show()
    }

    // Получение аудио из других приложений
    LaunchedEffect(sharedUri) {
        sharedUri?.let {
            addTrack(it)
        }
    }

    // Выбор аудио на телефоне
    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            addTrack(it)
        }
    }

    // Запуск выбранной композиции
    fun playTrack(track: Track) {

        val activePlayer = player

        if (activePlayer == null) {
            Toast.makeText(
                context,
                "Плеер ещё подключается",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        try {

            selectedTrack = track

            activePlayer.setMediaItem(
                MediaItem.fromUri(track.uri)
            )

            activePlayer.prepare()
            activePlayer.play()

        } catch (e: Exception) {

            Toast.makeText(
                context,
                "Не удалось открыть аудио",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Следующая композиция
    fun playNext() {

        val current = selectedTrack ?: return
        if (tracks.isEmpty()) return

        val index = tracks.indexOf(current)

        if (index >= 0) {
            playTrack(
                tracks[(index + 1) % tracks.size]
            )
        }
    }

    // Предыдущая композиция
    fun playPrevious() {

        val current = selectedTrack ?: return
        val activePlayer = player ?: return

        if (currentPosition > 3000L) {
            activePlayer.seekTo(0)
            return
        }

        if (tracks.isEmpty()) return

        val index = tracks.indexOf(current)

        if (index >= 0) {
            val previousIndex =
                (index - 1 + tracks.size) % tracks.size

            playTrack(tracks[previousIndex])
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Night,
            surface = Panel,
            primary = Purple,
            secondary = Blue
        )
    ) {

        if (showFullPlayer && selectedTrack != null) {

            FullPlayerScreen(
                track = selectedTrack!!,
                playing = playing,
                currentPosition = currentPosition,
                duration = duration,
                sliderPosition = sliderPosition,

                onBack = {
                    showFullPlayer = false
                },

                onPlayPause = {

                    val activePlayer = player

                    if (activePlayer != null) {

                        if (playing) {
                            activePlayer.pause()
                        } else {
                            if (activePlayer.currentMediaItem == null) {
                                selectedTrack?.let {
                                    playTrack(it)
                                }
                            } else {
                                activePlayer.play()
                            }
                        }
                    }
                },

                onNext = {
                    playNext()
                },

                onPrevious = {
                    playPrevious()
                },

                onSliderChange = {
                    sliderPosition = it
                    dragging = true
                },

                onSeekFinished = {
                    player?.let {
                        if (duration > 0) {
                            it.seekTo(
                                (sliderPosition * duration).toLong()
                            )
                        }
                    }

                    dragging = false
                }
            )

        } else {

            MainScreen(
                tracks = tracks,
                selectedTrack = selectedTrack,
                playing = playing,

                onAddMusic = {
                    audioPicker.launch(arrayOf("audio/*"))
                },

                onPlayTrack = {
                    playTrack(it)
                },

                onOpenPlayer = {
                    showFullPlayer = true
                },

                onPlayPause = {

                    val activePlayer = player

                    if (activePlayer != null) {

                        if (playing) {
                            activePlayer.pause()
                        } else {
                            if (activePlayer.currentMediaItem == null) {
                                selectedTrack?.let {
                                    playTrack(it)
                                }
                            } else {
                                activePlayer.play()
                            }
                        }
                    }
                },

                currentTab = currentTab,

                onTabChange = {
                    currentTab = it
                }
            )
        }
    }
}

// Главный экран приложения
@Composable
private fun MainScreen(
    tracks: List<Track>,
    selectedTrack: Track?,
    playing: Boolean,
    onAddMusic: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onOpenPlayer: () -> Unit,
    onPlayPause: () -> Unit,
    currentTab: String,
    onTabChange: (String) -> Unit
) {

    Column(
        Modifier
            .fillMaxSize()
            .background(Night)
    ) {

        Row(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                Modifier
                    .size(44.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(Purple, Blue)
                        ),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.GraphicEq,
                    null,
                    tint = Color.White,
                    modifier = Modifier.size(27.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column {
                Text(
                    "AI WAVE",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                )

                Text(
                    "MUSIC WITHOUT BORDERS",
                    color = Muted,
                    fontSize = 8.sp,
                    letterSpacing = 1.sp
                )
            }
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {

            Text(
                "Твоя музыка.",
                color = Color.White,
                fontSize = 29.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                "Добавляй, слушай и собирай свою коллекцию.",
                color = Muted,
                fontSize = 13.sp,
                modifier = Modifier.padding(
                    top = 5.dp,
                    bottom = 18.dp
                )
            )

            Button(
                onClick = onAddMusic,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Purple
                ),
                shape = RoundedCornerShape(16.dp)
            ) {

                Icon(Icons.Default.Add, null)

                Spacer(Modifier.width(8.dp))

                Text(
                    "Добавить музыку",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                "МОЯ МЕДИАТЕКА",
                color = Blue,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )

            Spacer(Modifier.height(12.dp))

            if (tracks.isEmpty()) {

                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {

                        Icon(
                            Icons.Default.LibraryMusic,
                            null,
                            tint = Purple,
                            modifier = Modifier.size(60.dp)
                        )

                        Spacer(Modifier.height(12.dp))

                        Text(
                            "Здесь пока нет музыки",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "Нажми «Добавить музыку», чтобы начать.",
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                }

            } else {

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    items(tracks) { track ->

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    Panel,
                                    RoundedCornerShape(15.dp)
                                )
                                .clickable {
                                    onPlayTrack(track)
                                }
                                .padding(13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {

                            Box(
                                Modifier
                                    .size(48.dp)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(Purple, Blue)
                                        ),
                                        RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {

                                Icon(
                                    Icons.Default.MusicNote,
                                    null,
                                    tint = Color.White
                                )
                            }

                            Spacer(Modifier.width(12.dp))

                            Column(
                                Modifier.weight(1f)
                            ) {

                                Text(
                                    track.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )

                                Text(
                                    track.artist,
                                    color = Muted,
                                    fontSize = 11.sp
                                )
                            }

                            IconButton(
                                onClick = {
                                    onPlayTrack(track)
                                }
                            ) {

                                Icon(
                                    Icons.Default.PlayCircle,
                                    null,
                                    tint = Blue,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Мини-плеер
        selectedTrack?.let { track ->

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .background(
                        Panel,
                        RoundedCornerShape(15.dp)
                    )
                    .clickable {
                        onOpenPlayer()
                    }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Icon(
                    Icons.Default.MusicNote,
                    null,
                    tint = Blue,
                    modifier = Modifier.size(30.dp)
                )

                Spacer(Modifier.width(10.dp))

                Column(
                    Modifier.weight(1f)
                ) {

                    Text(
            
                        track.title,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )

                    Text(
                        track.artist,
                        color = Muted,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }

                IconButton(
                    onClick = onPlayPause
                ) {
                    Icon(
                        imageVector = if (playing) {
                            Icons.Default.Pause
                        } else {
                            Icons.Default.PlayArrow
                        },
                        contentDescription = "Play/Pause",
                        tint = Color.White
                    )
                }
            }
        }

        // Нижняя навигация
        Row(
            Modifier
                .fillMaxWidth()
                .background(Panel)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            NavigationBarItem(
                selected = currentTab == "Медиатека",
                onClick = { onTabChange("Медиатека") },
                icon = {
                    Icon(Icons.Default.LibraryMusic, null)
                },
                label = { Text("Музыка") }
            )

            NavigationBarItem(
                selected = currentTab == "Поиск",
                onClick = { onTabChange("Поиск") },
                icon = {
                    Icon(Icons.Default.Search, null)
                },
                label = { Text("Поиск") }
            )

            NavigationBarItem(
                selected = currentTab == "Профиль",
                onClick = { onTabChange("Профиль") },
                icon = {
                    Icon(Icons.Default.Person, null)
                },
                label = { Text("Профиль") }
            )
        }
    }
}

@Composable
private fun FullPlayerScreen(
    track: Track,
    playing: Boolean,
    currentPosition: Long,
    duration: Long,
    sliderPosition: Float,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onSeekFinished: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF202044),
                        Night,
                        Color(0xFF080B16)
                    )
                )
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = "Назад",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(Modifier.weight(1f))

            Text(
                "AI WAVE PLAYER",
                color = Muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )

            Spacer(Modifier.weight(1f))

            Icon(
                Icons.Default.MoreVert,
                contentDescription = null,
                tint = Color.White
            )
        }

        Spacer(Modifier.weight(1f))

        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Purple,
                            Color(0xFF312E81),
                            Blue
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.GraphicEq,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(130.dp)
            )
        }

        Spacer(Modifier.height(38.dp))

        Text(
            track.title,
            color = Color.White,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2
        )

        Spacer(Modifier.height(8.dp))

        Text(
            track.artist,
            color = Muted,
            fontSize = 15.sp
        )

        Spacer(Modifier.height(30.dp))

        WaveVisualizer()

        Spacer(Modifier.height(25.dp))

        Slider(
            value = sliderPosition,
            onValueChange = onSliderChange,
            onValueChangeFinished = onSeekFinished,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = Blue,
                activeTrackColor = Purple,
                inactiveTrackColor = Panel
            )
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                formatTime(currentPosition),
                color = Muted,
                fontSize = 12.sp
            )

            Text(
                formatTime(duration),
                color = Muted,
                fontSize = 12.sp
            )
        }

        Spacer(Modifier.height(25.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {

            IconButton(onClick = onPrevious) {
                Icon(
                    Icons.Default.SkipPrevious,
                    contentDescription = "Предыдущий трек",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp)
                )
            }

            IconButton(
                onClick = onPlayPause,
                modifier = Modifier
                    .size(76.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(Purple, Blue)
                        ),
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = if (playing) {
                        Icons.Default.Pause
                    } else {
                        Icons.Default.PlayArrow
                    },
                    contentDescription = "Воспроизведение",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp)
                )
            }

            IconButton(onClick = onNext) {
                Icon(
                    Icons.Default.SkipNext,
                    contentDescription = "Следующий трек",
                    tint = Color.White,
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun WaveVisualizer() {

    val transition = rememberInfiniteTransition(
        label = "wave"
    )

    Row(
        Modifier
            .fillMaxWidth()
            .height(65.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {

        repeat(31) { index ->

            val height by transition.animateFloat(
                initialValue = 8f,
                targetValue = (15 + (index * 7 % 45)).toFloat(),
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 400 + index * 35,
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "bar_$index"
            )

            Box(
                Modifier
                    .padding(horizontal = 2.dp)
                    .width(4.dp)
                    .height(height.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Blue, Purple)
                        )
                    )
            )
        }
    }
}

private fun formatTime(milliseconds: Long): String {

    val totalSeconds = (milliseconds / 1000)
        .coerceAtLeast(0)

    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60

    return "%d:%02d".format(minutes, seconds)
}
