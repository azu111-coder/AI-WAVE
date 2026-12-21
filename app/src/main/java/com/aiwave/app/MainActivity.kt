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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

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

    var player by remember {
        mutableStateOf<MediaController?>(null)
    }

    // Подключение к фоновой службе воспроизведения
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

    // Отслеживание состояния воспроизведения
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

    // Добавление музыкального файла
    fun addTrack(uri: Uri) {

        if (tracks.any { it.uri == uri }) return

        try {
            resolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Не все приложения дают постоянный доступ к файлу.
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

    // Получение аудио из другого приложения
    LaunchedEffect(sharedUri) {
        sharedUri?.let {
            addTrack(it)
        }
    }

    // Выбор музыки на телефоне
    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            addTrack(it)
        }
    }

    // Запуск воспроизведения
    fun playTrack(track: Track) {

        val activePlayer = player

        if (activePlayer == null) {
            Toast.makeText(
                context,
                "Плеер ещё подключается. Попробуй через секунду.",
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

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Night,
            surface = Panel,
            primary = Purple,
            secondary = Blue
        )
    ) {

        Column(
            Modifier
                .fillMaxSize()
                .background(Night)
        ) {

            // Шапка приложения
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

            // Основная часть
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
                    onClick = {
                        audioPicker.launch(arrayOf("audio/*"))
                    },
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
                                        playTrack(track)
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
                                        playTrack(track)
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

            // Нижний мини-плеер
            selectedTrack?.let { track ->

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = 12.dp,
                            vertical = 6.dp
                        )
                        .background(
                            Panel,
                            RoundedCornerShape(15.dp)
                        )
                        .padding(8.dp),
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
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )

                        Text(
                            track.artist,
                            color = Muted,
                            fontSize = 10.sp
                        )
                    }

                    IconButton(
                        onClick = {
                            val activePlayer = player

                            if (activePlayer != null) {
                                if (playing) {
                                    activePlayer.pause()
                                } else {
                                    if (activePlayer.currentMediaItem == null) {
                                        playTrack(track)
                                    } else {
                                        activePlayer.play()
                                    }
                                }
                            }
                        }
                    ) {
                        Icon(
                            if (playing) {
                                Icons.Default.Pause
                            } else {
                                Icons.Default.PlayArrow
                            },
                            null,
                            tint = Color.White
                        )
                    }
                }
            }

            // Нижняя навигация
            NavigationBar(
                containerColor = Color(0xFF0D1220)
            ) {

                listOf(
                    "Главная",
                    "Медиатека",
                    "Профиль"
                ).forEach { tab ->

                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = {
                            currentTab = tab
                        },
                        icon = {

                            Icon(
                                when (tab) {
                                    "Главная" -> Icons.Default.Home
                                    "Медиатека" -> Icons.Default.LibraryMusic
                                    else -> Icons.Default.Person
                                },
                                contentDescription = tab
                            )
                        },
                        label = {
                            Text(
                                tab,
                                fontSize = 10.sp
                            )
                        }
                    )
                }
            }
        }
    }
}
