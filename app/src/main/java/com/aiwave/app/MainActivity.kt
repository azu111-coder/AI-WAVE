
@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.aiwave.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.MediaStore
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private val Black = Color(0xFF000000)
private val White = Color(0xFFFFFFFF)
private val Panel = Color(0xFF151515)
private val MidGray = Color(0xFF888888)
private val Green = Color(0xFF39F58A)
private val BorderGray = Color(0xFF333333)
private val PixelFont = FontFamily(Font(com.aiwave.app.R.font.pixelify_sans, FontWeight.Normal))

data class Track(
    val title: String,
    val artist: String,
    val uri: Uri
)

enum class AppTab {
    HOME, SEARCH, LIBRARY, VINYL, PRESETS, THEMES, SETTINGS
}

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
    // Keep the MediaController connection tied to the application, not to a
    // transient UI Context wrapper that may be replaced during navigation.
    val appContext = remember(context) { context.applicationContext }

    var playerDesign by remember { mutableStateOf(PlayerDesignSettings.load(context)) }
    fun updatePlayerDesign(next: PlayerDesign) {
        playerDesign = next
        PlayerDesignSettings.save(context, next)
    }

    val tracks = remember {
        mutableStateListOf<Track>().apply {
            val saved = context.getSharedPreferences("iway_player_prefs", android.content.Context.MODE_PRIVATE)
                .getString("local_tracks", null)
            if (!saved.isNullOrBlank()) {
                runCatching {
                    val array = org.json.JSONArray(saved)
                    for (index in 0 until array.length()) {
                        val item = array.getJSONObject(index)
                        val uri = Uri.parse(item.getString("uri"))
                        add(Track(item.getString("title"), item.optString("artist", "Локальная музыка"), uri))
                    }
                }
            }
        }
    }

    var selectedTrack by remember { mutableStateOf<Track?>(null) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var showFullPlayer by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    LaunchedEffect(selectedTab) {
        if (selectedTab == AppTab.SEARCH) selectedTab = AppTab.LIBRARY
    }
    var audioSessionId by remember { mutableIntStateOf(0) }
    var selectedPreset by remember { mutableStateOf(context.getSharedPreferences("iway_player_prefs", android.content.Context.MODE_PRIVATE).getString("eq_preset", "NORMAL") ?: "NORMAL") }
    var selectedSpatialMode by remember {
        mutableStateOf(
            when (context.getSharedPreferences("iway_player_prefs", android.content.Context.MODE_PRIVATE)
                .getString("spatial_mode", "SYSTEM") ?: "SYSTEM") {
                "OFF" -> "OFF"
                "STEREO_WIDE" -> "STEREO_WIDE"
                else -> "SYSTEM"
            }
        )
    }
    var spatialAvailable by remember { mutableStateOf(AudioSpatialSound.isSupported && AudioSpatialSound.isEnabled && AudioSpatialSound.isAvailable) }
    var spatialDiagnostics by remember { mutableStateOf(AudioSpatialSound.diagnosticSummary) }
    val scope = rememberCoroutineScope()
    val playerPrefs = remember { context.getSharedPreferences("iway_player_prefs", android.content.Context.MODE_PRIVATE) }
    var cloudSourceEnabled by remember { mutableStateOf(playerPrefs.getBoolean("library_cloud_source", false)) }
    fun setCloudSourceEnabled(enabled: Boolean) {
        cloudSourceEnabled = enabled
        playerPrefs.edit().putBoolean("library_cloud_source", enabled).apply()
    }
    // One persistent custom vinyl sleeve for the whole player, independent of the current track.
    var vinylArtworkUri by remember {
        mutableStateOf(playerPrefs.getString("vinyl_artwork_global", null))
    }
    LaunchedEffect(selectedTrack?.uri) {
        // Migrate an older per-track selection once, without letting later track changes reset it.
        if (vinylArtworkUri.isNullOrBlank()) {
            val legacyArtwork = selectedTrack?.uri?.let {
                playerPrefs.getString("vinyl_artwork_${it}", null)
            }
            if (!legacyArtwork.isNullOrBlank()) {
                vinylArtworkUri = legacyArtwork
                playerPrefs.edit().putString("vinyl_artwork_global", legacyArtwork).apply()
            }
        }
    }
    var visualStyle by remember { mutableStateOf(VisualizerStyle.fromId(playerPrefs.getString("visualizer_style", "RADIAL"))) }
    fun updateVisualStyle(style: VisualizerStyle) {
        visualStyle = style
        playerPrefs.edit().putString("visualizer_style", style.id).apply()
    }
    var shuffleEnabled by remember { mutableStateOf(playerPrefs.getBoolean("shuffle", false)) }
    var repeatMode by remember { mutableIntStateOf(playerPrefs.getInt("repeat_mode", Player.REPEAT_MODE_OFF)) }
    var playbackSpeed by remember { mutableFloatStateOf(playerPrefs.getFloat("playback_speed", 1f)) }
    var showPlayerTools by remember { mutableStateOf(false) }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var sleepTimerJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val favoriteUris = remember { mutableStateListOf<String>().apply { addAll(playerPrefs.getStringSet("favorites", emptySet()).orEmpty()) } }
    fun toggleFavorite(uri: Uri) {
        val key = uri.toString()
        if (favoriteUris.contains(key)) favoriteUris.remove(key) else favoriteUris.add(key)
        playerPrefs.edit().putStringSet("favorites", favoriteUris.toSet()).apply()
    }
    fun updateShuffle(enabled: Boolean) {
        shuffleEnabled = enabled
        playerPrefs.edit().putBoolean("shuffle", enabled).apply()
        controller?.shuffleModeEnabled = enabled
    }
    fun updateRepeat(mode: Int) {
        repeatMode = mode
        playerPrefs.edit().putInt("repeat_mode", mode).apply()
        controller?.repeatMode = mode
    }
    fun updateSpeed(speed: Float) {
        playbackSpeed = speed
        playerPrefs.edit().putFloat("playback_speed", speed).apply()
        controller?.setPlaybackParameters(PlaybackParameters(speed))
    }
    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerMinutes = minutes
        sleepTimerJob = scope.launch {
            delay(minutes * 60_000L)
            controller?.pause()
            sleepTimerMinutes = 0
            sleepTimerJob = null
        }
    }
    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerMinutes = 0
    }
    var equalizerBands by remember { mutableStateOf(AudioEqualizer.bands()) }
    val equalizerRange = AudioEqualizer.bandRange()
    val remoteTracks = remember { mutableStateListOf<Track>() }
    var remoteLoading by remember { mutableStateOf(false) }
    var remoteError by remember { mutableStateOf<String?>(null) }
    var downloadingCloudUri by remember { mutableStateOf<String?>(null) }
    var uploadingTrackUri by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    val deletePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val deletedUris = pendingDeleteTracks.map { it.uri }.toSet()
            tracks.removeAll { it.uri in deletedUris }
            if (selectedTrack?.uri?.let { it in deletedUris } == true) {
                controller?.stop()
                selectedTrack = null
                isPlaying = false
            }
            val saved = org.json.JSONArray()
            tracks.forEach { track -> saved.put(org.json.JSONObject().put("title", track.title).put("artist", track.artist).put("uri", track.uri.toString())) }
            playerPrefs.edit().putString("local_tracks", saved.toString()).apply()
            Toast.makeText(context, "Удалено треков: ${deletedUris.size}", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Удаление отменено", Toast.LENGTH_SHORT).show()
        }
        pendingDeleteTracks = emptyList()
    }

    fun uploadTrack(track: Track) {
        scope.launch {
            uploadingTrackUri = track.uri.toString()
            runCatching { SupabaseStorage.uploadAudioTrack(context, track) }
                .onSuccess { fileName ->
                    Toast.makeText(context, "Загружено в iWay Cloud: $fileName", Toast.LENGTH_LONG).show()
                    remoteLoading = true
                    runCatching { SupabaseStorage.listAudioTracks(context) }
                        .onSuccess { remoteTracks.clear(); remoteTracks.addAll(it) }
                        .onFailure { remoteError = it.message ?: "Не удалось обновить облако" }
                    remoteLoading = false
                }
                .onFailure { error ->
                    Toast.makeText(context, error.message ?: "Не удалось загрузить трек. Проверьте права Storage.", Toast.LENGTH_LONG).show()
                }
            uploadingTrackUri = null
        }
    }

    fun deleteLocalTracks(selected: List<Track>) {
        if (selected.isEmpty()) return
        val mediaTracks = selected.filter { it.uri.authority == "media" }
        val mediaUris = mediaTracks.map { it.uri }
        val documentUris = selected.filter { it.uri.authority != "media" }
        try {
            val deleted = mutableSetOf<Uri>()
            documentUris.forEach { track ->
                val ok = runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, track.uri) }.getOrDefault(false)
                if (ok) deleted.add(track.uri)
            }
            if (android.os.Build.VERSION.SDK_INT >= 30 && mediaUris.isNotEmpty()) {
                pendingDeleteTracks = mediaTracks
                if (deleted.isNotEmpty()) {
                    tracks.removeAll { it.uri in deleted }
                    if (selectedTrack?.uri?.let { it in deleted } == true) {
                        controller?.stop()
                        selectedTrack = null
                        isPlaying = false
                    }
                    val saved = org.json.JSONArray()
                    tracks.forEach { track -> saved.put(org.json.JSONObject().put("title", track.title).put("artist", track.artist).put("uri", track.uri.toString())) }
                    playerPrefs.edit().putString("local_tracks", saved.toString()).apply()
                }
                val request = MediaStore.createDeleteRequest(context.contentResolver, mediaUris)
                deletePermissionLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                return
            }
            mediaUris.forEach { uri ->
                if (context.contentResolver.delete(uri, null, null) > 0) deleted.add(uri)
            }
            tracks.removeAll { it.uri in deleted }
            if (selectedTrack?.uri?.let { it in deleted } == true) {
                controller?.stop()
                selectedTrack = null
                isPlaying = false
            }
            val saved = org.json.JSONArray()
            tracks.forEach { track -> saved.put(org.json.JSONObject().put("title", track.title).put("artist", track.artist).put("uri", track.uri.toString())) }
            playerPrefs.edit().putString("local_tracks", saved.toString()).apply()
            Toast.makeText(context, "Удалено: ${deleted.size} из ${selected.size}", Toast.LENGTH_SHORT).show()
        } catch (error: Exception) {
            Toast.makeText(context, "Не удалось удалить файлы: ${error.message ?: "ошибка доступа"}", Toast.LENGTH_LONG).show()
        }
    }

    fun downloadCloudTrack(track: Track) {
        if (track.uri.scheme == "file") {
            Toast.makeText(context, "Трек уже сохранён в памяти iWay", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            downloadingCloudUri = track.uri.toString()
            runCatching { SupabaseStorage.downloadAudioTrack(context, track) }
                .onSuccess { localTrack ->
                    val index = remoteTracks.indexOfFirst { it.title == track.title }
                    if (index >= 0) remoteTracks[index] = localTrack
                    Toast.makeText(context, "Сохранено в iWay: ${track.title}", Toast.LENGTH_LONG).show()
                }
                .onFailure { error ->
                    Toast.makeText(context, error.message ?: "Не удалось скачать трек", Toast.LENGTH_LONG).show()
                }
            downloadingCloudUri = null
        }
    }

    fun refreshRemoteTracks() {
        scope.launch {
            remoteLoading = true
            remoteError = null
            runCatching { SupabaseStorage.listAudioTracks(context) }
                .onSuccess { result ->
                    remoteTracks.clear()
                    remoteTracks.addAll(result)
                }
                .onFailure { error ->
                    remoteError = error.message ?: "Не удалось получить список музыки"
                }
            remoteLoading = false
        }
    }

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
        val savedTracks = org.json.JSONArray()
        tracks.forEach { track ->
            savedTracks.put(org.json.JSONObject().put("title", track.title).put("artist", track.artist).put("uri", track.uri.toString()))
        }
        context.getSharedPreferences("iway_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("local_tracks", savedTracks.toString()).apply()
    }

    fun scanDeviceAudio() {
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                val result = mutableListOf<Track>()
                val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.IS_MUSIC
                )
                context.contentResolver.query(
                    collection,
                    projection,
                    "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                    null,
                    "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idColumn)
                        val uri = ContentUris.withAppendedId(collection, id)
                        val title = cursor.getString(titleColumn) ?: "Без названия"
                        val artist = cursor.getString(artistColumn)
                            ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                            ?: "Локальная музыка"
                        result.add(Track(title, artist, uri))
                    }
                }
                result
            }
            val existing = tracks.map { it.uri.toString() }.toHashSet()
            tracks.addAll(found.filter { existing.add(it.uri.toString()) })
            val savedTracks = org.json.JSONArray()
            tracks.forEach { track ->
                savedTracks.put(
                    org.json.JSONObject()
                        .put("title", track.title)
                        .put("artist", track.artist)
                        .put("uri", track.uri.toString())
                )
            }
            playerPrefs.edit().putString("local_tracks", savedTracks.toString()).apply()
            Toast.makeText(context, "Найдено аудиофайлов: ${found.size}", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPermission = if (android.os.Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) scanDeviceAudio()
        else Toast.makeText(context, "Без доступа к аудиофайлам iWay не сможет показать музыку телефона.", Toast.LENGTH_LONG).show()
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

    // Load cloud tracks and request access to the phone's music library.
    // Load the cloud library automatically when iWay opens.
    LaunchedEffect(Unit) {
        refreshRemoteTracks()
        val permissionGranted = ContextCompat.checkSelfPermission(
            context,
            audioPermission
        ) == PackageManager.PERMISSION_GRANTED
        if (permissionGranted) scanDeviceAudio()
        else audioPermissionLauncher.launch(audioPermission)
    }


    DisposableEffect(appContext) {
        val token = SessionToken(
            appContext,
            ComponentName(appContext, PlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, token).buildAsync()
        var disposed = false

        future.addListener(
            {
                if (!disposed) {
                    controller = runCatching { future.get() }.getOrNull()
                }
            },
            ContextCompat.getMainExecutor(appContext)
        )

        onDispose {
            disposed = true
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    LaunchedEffect(audioSessionId) {
        if (audioSessionId > 0) {
            AudioEqualizer.applyPreset(selectedPreset)
            equalizerBands = AudioEqualizer.bands()
        }
    }

    LaunchedEffect(controller, selectedSpatialMode) {
        val player = controller ?: return@LaunchedEffect
        runCatching {
            player.setAudioAttributes(AudioSpatialSound.buildAudioAttributes(selectedSpatialMode), true)
        }
        AudioSpatialSound.applyMode(selectedSpatialMode)
        AudioSpatialSound.refresh()
        spatialAvailable = AudioSpatialSound.isSupported && AudioSpatialSound.isEnabled && AudioSpatialSound.isAvailable
        spatialDiagnostics = AudioSpatialSound.diagnosticSummary
    }

    LaunchedEffect(controller) {
        val player = controller ?: return@LaunchedEffect
        runCatching {
            player.shuffleModeEnabled = shuffleEnabled
            player.repeatMode = repeatMode
            player.setPlaybackParameters(PlaybackParameters(playbackSpeed))
        }

        val playbackErrorListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(
                    context,
                    "Ошибка воспроизведения: ${error.errorCodeName}",
                    Toast.LENGTH_LONG
                ).show()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val uri = mediaItem?.localConfiguration?.uri ?: return
                selectedTrack = (tracks + remoteTracks).firstOrNull { it.uri == uri }
                    ?: selectedTrack
            }
        }
        player.addListener(playbackErrorListener)
        try {
        while (true) {
            isPlaying = player.isPlaying
            currentPosition = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)

            val currentSession = AudioSessionBridge.sessionId
            if (currentSession > 0 && currentSession != audioSessionId) {
                audioSessionId = currentSession
                equalizerBands = AudioEqualizer.bands()
            }
            AudioSpatialSound.refresh()
            spatialAvailable = AudioSpatialSound.isSupported && AudioSpatialSound.isEnabled && AudioSpatialSound.isAvailable
            spatialDiagnostics = AudioSpatialSound.diagnosticSummary

            delay(500)
        }
        } finally {
            player.removeListener(playbackErrorListener)
        }
    }

    fun mediaItemFor(track: Track): MediaItem {
        val isCloudTrack = track.artist == "iWay Cloud" ||
            track.uri.scheme == "https"
        if (!isCloudTrack) return MediaItem.fromUri(track.uri)

        val mimeType = when (track.uri.lastPathSegment.orEmpty().substringAfterLast('.', "").lowercase()) {
            "mp3" -> "audio/mpeg"
            "m4a", "m4b" -> "audio/mp4"
            "aac" -> "audio/aac"
            "ogg", "oga", "opus" -> "audio/ogg"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            else -> null
        }
        return MediaItem.Builder().setUri(track.uri).apply {
            if (mimeType != null) setMimeType(mimeType)
        }.build()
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
            // Build a playlist from the currently selected library source only.
            // Local and cloud tracks must never be mixed in one playback queue.
            val sourceTracks = (if (cloudSourceEnabled) remoteTracks else tracks).toList()
            val queue = if (sourceTracks.any { it.uri == track.uri }) sourceTracks else listOf(track)
            val startIndex = queue.indexOfFirst { it.uri == track.uri }.coerceAtLeast(0)
            val mediaItems = queue.map(::mediaItemFor)

            selectedTrack = track
            player.setMediaItems(mediaItems, startIndex, C.TIME_UNSET)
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

    fun applyEqualizerPreset(name: String) {
        selectedPreset = name
        playerPrefs.edit().putString("eq_preset", name).apply()
        AudioEqualizer.applyPreset(name)
        equalizerBands = AudioEqualizer.bands()
    }

    fun updateEqualizerBand(index: Int, level: Int) {
        AudioEqualizer.setBandLevel(index, level)
        equalizerBands = AudioEqualizer.bands()
    }

    fun updateSpatialMode(mode: String) {
        selectedSpatialMode = mode
        playerPrefs.edit().putString("spatial_mode", mode).apply()
        AudioSpatialSound.applyMode(mode)
        runCatching {
            controller?.setAudioAttributes(AudioSpatialSound.buildAudioAttributes(mode), true)
        }
        AudioSpatialSound.refresh()
        spatialAvailable = AudioSpatialSound.isSupported && AudioSpatialSound.isEnabled && AudioSpatialSound.isAvailable
        spatialDiagnostics = AudioSpatialSound.diagnosticSummary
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
        controller?.let { player ->
            if (player.hasNextMediaItem()) player.seekToNextMediaItem()
        }
    }

    fun playPrevious() {
        controller?.let { player ->
            if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
            else player.seekTo(0, 0L)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(playerDesign.accentColor),
            onPrimary = Color(playerDesign.backgroundColor),
            background = Black,
            surface = Panel,
            onBackground = White,
            onSurface = White
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(playerDesign.backgroundColor)
        ) {
            CompositionLocalProvider(LocalPlayerDesign provides playerDesign) {
            when {
                showFullPlayer && selectedTrack != null -> {
                    FullPlayerScreen(
                        track = selectedTrack!!,
                        isPlaying = isPlaying,
                        currentPosition = currentPosition,
                        duration = duration,
                        onBack = { showFullPlayer = false },
                        onPlayPause = { togglePlayback() },
                        onNext = { playNext() },
                        onPrevious = { playPrevious() },
                        onSeek = { controller?.seekTo(it) },
                        isFavorite = selectedTrack!!.uri.toString() in favoriteUris,
                        onToggleFavorite = { toggleFavorite(selectedTrack!!.uri) },
                        onOpenTools = { showPlayerTools = true },
                        selectedTab = selectedTab,
                        onNavigate = { tab -> selectedTab = tab; showFullPlayer = false },
                        audioSessionId = audioSessionId,
                        visualStyle = visualStyle,
                        customArtworkUri = vinylArtworkUri
                    )
                }

                else -> {
                    MainNavigation(
                        selectedTab = selectedTab,
                        playerDesign = playerDesign,
                        onPlayerDesignChange = { updatePlayerDesign(it) },
                        onResetPlayerDesign = { updatePlayerDesign(PlayerDesignSettings.defaults(context)) },
                        visualStyle = visualStyle,
                        onVisualStyleChange = { updateVisualStyle(it) },
                        sessionId = audioSessionId,
                        selectedPreset = selectedPreset,
                        equalizerBands = equalizerBands,
                        equalizerMin = equalizerRange.first,
                        equalizerMax = equalizerRange.last,
                        onPresetSelected = { applyEqualizerPreset(it) },
                         spatialMode = selectedSpatialMode,
                         spatialAvailable = spatialAvailable,
                         spatialDiagnostics = spatialDiagnostics,
                         onSpatialModeSelected = { updateSpatialMode(it) },
                        onEqualizerBandChanged = { index, level -> updateEqualizerBand(index, level) },
                        onTabSelected = { selectedTab = it },
                        tracks = tracks,
                        favoriteTracks = (tracks + remoteTracks).filter { it.uri.toString() in favoriteUris },
                        cloudSourceEnabled = cloudSourceEnabled,
                        onCloudSourceChanged = { setCloudSourceEnabled(it) },
                        uploadingTrackUri = uploadingTrackUri,
                        onUploadTrack = { uploadTrack(it) },
                        remoteTracks = remoteTracks,
                        remoteLoading = remoteLoading,
                        remoteError = remoteError,
                        downloadingCloudUri = downloadingCloudUri,
                        onRefreshRemote = { refreshRemoteTracks() },
                        onDownloadCloudTrack = { downloadCloudTrack(it) },
                        onDeleteTracks = { deleteLocalTracks(it) },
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
                        },
                        vinylArtworkUri = vinylArtworkUri,
                        onArtworkSelected = { uri ->
                            vinylArtworkUri = uri
                            playerPrefs.edit().putString("vinyl_artwork_global", uri).apply()
                        }
                    )
                }
            }
            if (showPlayerTools) {
                PlayerToolsDialog(
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    playbackSpeed = playbackSpeed,
                    sleepTimerMinutes = sleepTimerMinutes,
                    onShuffleChange = { updateShuffle(it) },
                    onRepeatChange = { updateRepeat(it) },
                    onSpeedChange = { updateSpeed(it) },
                    onSleepTimer = { startSleepTimer(it) },
                    onCancelSleepTimer = { cancelSleepTimer() },
                    onDismiss = { showPlayerTools = false }
                )
            }
            }
        }
    }
}

@Composable
fun MainNavigation(
    selectedTab: AppTab,
    playerDesign: PlayerDesign,
    onPlayerDesignChange: (PlayerDesign) -> Unit,
    onResetPlayerDesign: () -> Unit,
    visualStyle: VisualizerStyle,
    onVisualStyleChange: (VisualizerStyle) -> Unit,
    sessionId: Int,
    selectedPreset: String,
    equalizerBands: List<EqualizerBand>,
    equalizerMin: Int,
    equalizerMax: Int,
    onPresetSelected: (String) -> Unit,
    spatialMode: String,
    spatialAvailable: Boolean,
    spatialDiagnostics: String,
    onSpatialModeSelected: (String) -> Unit,
    onEqualizerBandChanged: (Int, Int) -> Unit,
    onTabSelected: (AppTab) -> Unit,
    tracks: List<Track>,
    favoriteTracks: List<Track>,
    cloudSourceEnabled: Boolean,
    onCloudSourceChanged: (Boolean) -> Unit,
    uploadingTrackUri: String?,
    onUploadTrack: (Track) -> Unit,
    remoteTracks: List<Track>,
    remoteLoading: Boolean,
    remoteError: String?,
    downloadingCloudUri: String?,
    onRefreshRemote: () -> Unit,
    onDownloadCloudTrack: (Track) -> Unit,
    onDeleteTracks: (List<Track>) -> Unit,
    selectedTrack: Track?,
    isPlaying: Boolean,
    onAddTrack: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
    vinylArtworkUri: String?,
    onArtworkSelected: (String?) -> Unit
) {
    val tabStateHolder = rememberSaveableStateHolder()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(playerDesign.backgroundBrush)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            tabStateHolder.SaveableStateProvider(selectedTab.name) {
            when (selectedTab) {
                AppTab.HOME -> HomeScreen(
                    tracks, selectedTrack, isPlaying, sessionId, visualStyle,
                    onAddTrack, onPlayTrack, onPlayPause, onOpenPlayer
                )

                AppTab.SEARCH, AppTab.LIBRARY -> LibraryScreen(
                    tracks, favoriteTracks, cloudSourceEnabled, onCloudSourceChanged,
                    uploadingTrackUri, onUploadTrack,
                    remoteTracks, remoteLoading, remoteError, downloadingCloudUri,
                    onRefreshRemote, onDownloadCloudTrack,
                    onDeleteTracks, selectedTrack, onPlayTrack, onAddTrack
                )

                AppTab.VINYL -> VinylStudioScreen(
                    track = selectedTrack,
                    selectedArtworkUri = vinylArtworkUri,
                    onArtworkSelected = onArtworkSelected,
                    onBack = { onTabSelected(AppTab.LIBRARY) }
                )

                AppTab.PRESETS -> PresetsScreen(
                    selectedPreset = selectedPreset,
                    bands = equalizerBands,
                    minimum = equalizerMin,
                    maximum = equalizerMax,
                    onPresetSelected = onPresetSelected,
                    spatialMode = spatialMode,
                    spatialAvailable = spatialAvailable,
                    spatialDiagnostics = spatialDiagnostics,
                    onSpatialModeSelected = onSpatialModeSelected,
                    onBandChanged = onEqualizerBandChanged
                )

                AppTab.THEMES -> ThemeStoreScreen(
                    design = playerDesign,
                    onApplyTheme = onPlayerDesignChange,
                    visualStyle = visualStyle,
                    onVisualStyleChange = onVisualStyleChange
                )

                AppTab.SETTINGS -> StudioScreen(
                    design = playerDesign,
                    onDesignChange = onPlayerDesignChange,
                    onReset = onResetPlayerDesign,
                    track = selectedTrack,
                    artworkUri = vinylArtworkUri,
                    onArtworkSelected = onArtworkSelected
                )
            }
            }
        }

        if (selectedTrack != null) {
            MiniPlayer(
                track = selectedTrack,
                isPlaying = isPlaying,
                onPlayPause = onPlayPause,
                onClick = onOpenPlayer
            )
        }

        NavigationBar(
            containerColor = playerDesign.background,
            contentColor = Color(playerDesign.accentColor)
        ) {
            val tabs = listOf(
                AppTab.HOME to "ГЛАВНАЯ",
                AppTab.LIBRARY to "МЕДИАТЕКА",
                AppTab.PRESETS to "AUDIO LAB",
                AppTab.THEMES to "ТЕМЫ",
                AppTab.SETTINGS to "STUDIO"
            )

            tabs.forEach { (tab, label) ->
                NavigationBarItem(
                    selected = selectedTab == tab,
                    onClick = { onTabSelected(tab) },
                    icon = {
                        val image = when (tab) {
                            AppTab.HOME -> Icons.Filled.Home
                            AppTab.SEARCH -> Icons.Filled.LibraryMusic
                            AppTab.LIBRARY -> Icons.Filled.LibraryMusic
                            AppTab.VINYL -> Icons.Filled.LibraryMusic
                            AppTab.PRESETS -> Icons.Filled.Tune
                            AppTab.THEMES -> Icons.Filled.Tune
                            AppTab.SETTINGS -> Icons.Filled.Settings
                        }
                        Icon(imageVector = image, contentDescription = label)
                    },
                    label = {
                        Text(
                            text = label,
                            modifier = Modifier.fillMaxWidth(),
                            fontSize = 7.sp,
                            letterSpacing = 0.25.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(playerDesign.accentColor),
                        selectedTextColor = Color(playerDesign.accentColor),
                        unselectedIconColor = Color(playerDesign.accentColor).copy(alpha = 0.55f),
                        unselectedTextColor = Color(playerDesign.accentColor).copy(alpha = 0.55f),
                        indicatorColor = Panel
                    )
                )
            }
        }
    }
}
@Composable
fun ScreenTitle(
    title: String,
    subtitle: String
) {
    val design = LocalPlayerDesign.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = title,
            color = design.accent,
            fontSize = (27 * design.textScale).sp,
            lineHeight = (33 * design.textScale).sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp
        )
        Text(
            text = subtitle,
            color = design.accent.copy(alpha = 0.62f),
            fontSize = (10 * design.textScale).sp,
            letterSpacing = 3.sp
        )
    }
}

@Composable
fun HomeScreen(
    tracks: List<Track>,
    selectedTrack: Track?,
    isPlaying: Boolean,
    sessionId: Int,
    visualStyle: VisualizerStyle,
    onAddTrack: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayPause: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    val design = LocalPlayerDesign.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalPlayerDesign.current.backgroundBrush)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(28.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(
                    "iWΛY",
                    color = White,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
                Text(
                    "МУЗЫКА ПО-ТВОЕМУ_",
                    color = MidGray,
                    fontSize = 9.sp,
                    letterSpacing = 3.sp
                )
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = onAddTrack,
                colors = ButtonDefaults.buttonColors(
                    containerColor = design.accent.copy(alpha = design.buttonAlpha),
                    contentColor = design.accent.copy(alpha = design.iconAlpha)
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("+ ДОБАВИТЬ", fontWeight = FontWeight.Black)
            }
        }

        Spacer(Modifier.height(25.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF050607), Color(0xFF171A1C), Color(0xFF050607))
                    )
                )
        ) {
            AudioReactiveRays(
                modifier = Modifier.fillMaxSize(),
                sessionId = sessionId,
                isPlaying = isPlaying,
                style = visualStyle
            )
            if (visualStyle == VisualizerStyle.RADIAL) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "iWΛY",
                        color = design.accent,
                        fontSize = 27.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.sp
                    )
                    Text(
                        "SOUND IN MOTION",
                        color = design.accent.copy(alpha = 0.62f),
                        fontSize = 8.sp,
                        letterSpacing = 2.5.sp
                    )
                }
            }
            Text(
                "01 / iWAY",
                color = MidGray,
                fontSize = 9.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
            )
        }

        Spacer(Modifier.height(25.dp))

        ScreenTitle(
            "НЕДАВНЯЯ МУЗЫКА",
            "ТВОЯ МУЗЫКАЛЬНАЯ КОЛЛЕКЦИЯ"
        )

        Spacer(Modifier.height(12.dp))

        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("♫", color = White, fontSize = 50.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "ТВОЯ МЕДИАТЕКА ПОКА ПУСТА",
                        color = White,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(15.dp))
                    Button(
                        onClick = onAddTrack,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = White,
                            contentColor = Black
                        )
                    ) {
                        Text("ДОБАВИТЬ ПЕРВЫЙ ТРЕК")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                itemsIndexed(tracks) { index, track ->
                    TrackRow(
                        track = track,
                        number = index + 1,
                        isSelected = selectedTrack?.uri == track.uri,
                        onClick = { onPlayTrack(track) }
                    )
                }
            }
        }
    }
}

@Composable
fun SearchScreen(
    tracks: List<Track>,
    selectedTrack: Track?,
    onPlayTrack: (Track) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalPlayerDesign.current.backgroundBrush)
            .padding(20.dp)
    ) {
        Spacer(Modifier.height(25.dp))

        ScreenTitle("ПОИСК", "НАЙДИ СВОЮ МУЗЫКУ")

        Spacer(Modifier.height(25.dp))

        BasicTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(LocalPlayerDesign.current.panel)
                .padding(16.dp),
            singleLine = true,
            textStyle = TextStyle(
                color = White,
                fontSize = 15.sp
            ),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            "ПОИСК ТРЕКОВ...",
                            color = MidGray,
                            fontSize = 13.sp
                        )
                    }
                    inner()
                }
            }
        )

        Spacer(Modifier.height(18.dp))

        val results = tracks.filter {
            it.title.contains(query, true) ||
                it.artist.contains(query, true)
        }

        LazyColumn {
            itemsIndexed(results) { index, track ->
                TrackRow(
                    track = track,
                    number = index + 1,
                    isSelected = selectedTrack?.uri == track.uri,
                    onClick = { onPlayTrack(track) }
                )
            }
        }
    }
}

@Composable
private fun StudioScreen(
    design: PlayerDesign,
    onDesignChange: (PlayerDesign) -> Unit,
    onReset: () -> Unit,
    track: Track?,
    artworkUri: String?,
    onArtworkSelected: (String?) -> Unit
) {
    var showVinylStudio by rememberSaveable { mutableStateOf(false) }
    if (showVinylStudio) {
        VinylStudioScreen(
            track = track,
            selectedArtworkUri = artworkUri,
            onArtworkSelected = onArtworkSelected,
            onBack = { showVinylStudio = false }
        )
    } else {
        Column(Modifier.fillMaxSize().background(design.backgroundBrush)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(12.dp)).background(design.panel)
                    .clickable { showVinylStudio = true }
                    .padding(horizontal = 15.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("◉", color = design.accent, fontSize = 25.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("VINYL STUDIO", color = White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("СВОИ ОБЛОЖКИ И ВИНИЛОВЫЕ ПЛАСТИНКИ", color = MidGray, fontSize = 8.sp, letterSpacing = 0.6.sp)
                }
                Text("›", color = design.accent, fontSize = 24.sp)
            }
            Box(Modifier.weight(1f)) {
                ThemeEditorScreen(design, onDesignChange, onReset)
            }
        }
    }
}

@Composable
fun LibraryScreen(
    tracks: List<Track>,
    favoriteTracks: List<Track>,
    cloudSourceEnabled: Boolean,
    onCloudSourceChanged: (Boolean) -> Unit,
    uploadingTrackUri: String?,
    onUploadTrack: (Track) -> Unit,
    remoteTracks: List<Track>,
    remoteLoading: Boolean,
    remoteError: String?,
    downloadingCloudUri: String?,
    onRefreshRemote: () -> Unit,
    onDownloadCloudTrack: (Track) -> Unit,
    onDeleteTracks: (List<Track>) -> Unit,
    selectedTrack: Track?,
    onPlayTrack: (Track) -> Unit,
    onAddTrack: () -> Unit
) {
    var selectionMode by remember { mutableStateOf(false) }
    val selectedUris = remember { mutableStateListOf<String>() }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val design = LocalPlayerDesign.current
    val filteredTracks = tracks.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
    val filteredFavorites = favoriteTracks.filter { track ->
        val isCloudTrack = remoteTracks.any { it.uri == track.uri }
        isCloudTrack == cloudSourceEnabled && (track.title.contains(query, true) || track.artist.contains(query, true))
    }
    val filteredRemoteTracks = remoteTracks.filter { it.title.contains(query, true) || it.artist.contains(query, true) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(design.backgroundBrush)
            .padding(20.dp)
    ) {
        Spacer(Modifier.height(25.dp))
        ScreenTitle("МЕДИАТЕКА", "ТЕЛЕФОН + ОБЛАКО iWAY")
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(design.panel).padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = "Поиск", tint = MidGray, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = TextStyle(color = White, fontSize = 14.sp),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text("ПОИСК В МЕДИАТЕКЕ...", color = MidGray, fontSize = 12.sp)
                        inner()
                    }
                }
            )
            if (query.isNotEmpty()) {
                Text("×", color = MidGray, fontSize = 20.sp,
                    modifier = Modifier.clickable { query = "" }.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(design.panel).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("ИСТОЧНИК МУЗЫКИ", color = White, fontSize = 10.sp, letterSpacing = 1.5.sp)
                Text(if (cloudSourceEnabled) "iWAY CLOUD" else "ПАМЯТЬ ТЕЛЕФОНА", color = design.accent, fontSize = 9.sp)
            }
            Text("ТЕЛЕФОН", color = if (!cloudSourceEnabled) design.accent else MidGray, fontSize = 8.sp)
            Switch(
                checked = cloudSourceEnabled,
                onCheckedChange = onCloudSourceChanged,
                colors = SwitchDefaults.colors(checkedThumbColor = Black, checkedTrackColor = design.accent, uncheckedThumbColor = White, uncheckedTrackColor = BorderGray)
            )
            Text("ОБЛАКО", color = if (cloudSourceEnabled) design.accent else MidGray, fontSize = 8.sp)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (selectionMode && !cloudSourceEnabled) "ВЫБРАНО: ${selectedUris.size}"
                else if (cloudSourceEnabled) "ТРЕКОВ В ОБЛАКЕ: ${remoteTracks.size}"
                else "ТРЕКОВ НА ТЕЛЕФОНЕ: ${tracks.size}",
                color = design.accent, fontSize = 10.sp, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f)
            )
            if (selectionMode && !cloudSourceEnabled) {
                TextButton(onClick = { selectedUris.clear(); selectionMode = false }) { Text("ОТМЕНА", color = MidGray, fontSize = 9.sp) }
                TextButton(onClick = { showDeleteConfirmation = true }, enabled = selectedUris.isNotEmpty()) { Text("УДАЛИТЬ", color = Color(0xFFFF7777), fontSize = 10.sp) }
            }
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            if (filteredFavorites.isNotEmpty()) {
                item {
                    Text("★ ИЗБРАННОЕ", color = Green, fontSize = 11.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(6.dp))
                }
                itemsIndexed(filteredFavorites) { index, track ->
                    TrackRow(track, index + 1, selectedTrack?.uri == track.uri, onClick = { onPlayTrack(track) })
                }
                item { Spacer(Modifier.height(14.dp)); Text("МОЯ МУЗЫКА", color = MidGray, fontSize = 10.sp, letterSpacing = 2.sp) }
            }
            if (query.isNotBlank() && filteredFavorites.isEmpty() &&
                (if (cloudSourceEnabled) filteredRemoteTracks.isEmpty() else filteredTracks.isEmpty())) {
                item { Text("НИЧЕГО НЕ НАЙДЕНО", color = MidGray, fontSize = 11.sp, modifier = Modifier.padding(vertical = 18.dp)) }
            }
            if (!cloudSourceEnabled) itemsIndexed(filteredTracks) { index, track ->
                val isMarked = track.uri.toString() in selectedUris
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (selectionMode) {
                        Checkbox(checked = isMarked, onCheckedChange = { checked ->
                            if (checked) { if (!isMarked) selectedUris.add(track.uri.toString()) }
                            else selectedUris.remove(track.uri.toString())
                        }, colors = CheckboxDefaults.colors(checkedColor = design.accent, uncheckedColor = MidGray))
                    }
                    Box(Modifier.weight(1f)) {
                        TrackRow(
                            track, index + 1, selectedTrack?.uri == track.uri,
                            onClick = {
                                if (selectionMode) {
                                    if (isMarked) selectedUris.remove(track.uri.toString()) else selectedUris.add(track.uri.toString())
                                } else onPlayTrack(track)
                            },
                            onLongClick = {
                                if (!selectionMode) selectionMode = true
                                if (track.uri.toString() !in selectedUris) selectedUris.add(track.uri.toString())
                            }
                        )
                    }
                    if (!selectionMode) TextButton(onClick = { onUploadTrack(track) }, enabled = uploadingTrackUri != track.uri.toString()) {
                        Text(if (uploadingTrackUri == track.uri.toString()) "…" else "↑ CLOUD", color = Green, fontSize = 9.sp)
                    }
                }
            }
            if (cloudSourceEnabled) item {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ОБЛАКО iWAY", color = White, fontSize = 17.sp, fontWeight = FontWeight.Black)
                        Text("ОБЛАЧНАЯ МУЗЫКА", color = MidGray, fontSize = 9.sp, letterSpacing = 2.sp)
                    }
                    TextButton(onClick = onRefreshRemote, enabled = !remoteLoading) {
                        Text(if (remoteLoading) "ЗАГРУЗКА…" else "↻ ОБНОВИТЬ", color = White)
                    }
                }
                if (remoteError != null) {
                    Text(remoteError, color = Color(0xFFFF7777), fontSize = 11.sp)
                } else if (!remoteLoading && remoteTracks.isEmpty()) {
                    Text("В облаке пока нет аудиофайлов", color = MidGray, fontSize = 11.sp)
                }
            }
            if (cloudSourceEnabled) itemsIndexed(filteredRemoteTracks) { index, track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        TrackRow(track, index + 1, selectedTrack?.uri == track.uri, onClick = { onPlayTrack(track) })
                    }
                    val savedLocally = track.uri.scheme == "file"
                    TextButton(
                        onClick = { if (!savedLocally) onDownloadCloudTrack(track) },
                        enabled = savedLocally || downloadingCloudUri != track.uri.toString()
                    ) {
                        Text(
                            when {
                                savedLocally -> "✓ OFFLINE"
                                downloadingCloudUri == track.uri.toString() -> "…"
                                else -> "↓ СКАЧАТЬ"
                            },
                            color = if (savedLocally) Green else White,
                            fontSize = 9.sp
                        )
                    }
                }
            }
        }
        if (showDeleteConfirmation) {
            AlertDialog(
                onDismissRequest = { showDeleteConfirmation = false },
                containerColor = Panel,
                title = { Text("УДАЛИТЬ ТРЕКИ?", color = White) },
                text = { Text("Будет запрошено разрешение Android на удаление ${selectedUris.size} локальных файлов с телефона. Облачные треки не затрагиваются.", color = MidGray) },
                confirmButton = {
                    TextButton(onClick = {
                        val chosen = tracks.filter { it.uri.toString() in selectedUris }
                        showDeleteConfirmation = false
                        selectionMode = false
                        selectedUris.clear()
                        onDeleteTracks(chosen)
                    }) { Text("УДАЛИТЬ", color = Color(0xFFFF7777)) }
                },
                dismissButton = { TextButton(onClick = { showDeleteConfirmation = false }) { Text("ОТМЕНА", color = White) } }
            )
        }
        if (!cloudSourceEnabled) Button(
            onClick = onAddTrack,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black),
            shape = RoundedCornerShape(8.dp)
        ) { Text("+ ДОБАВИТЬ МУЗЫКУ") }
    }
}
@Composable
fun PresetsScreen(
    selectedPreset: String,
    bands: List<EqualizerBand>,
    minimum: Int,
    maximum: Int,
    onPresetSelected: (String) -> Unit,
    spatialMode: String,
    spatialAvailable: Boolean,
    spatialDiagnostics: String,
    onSpatialModeSelected: (String) -> Unit,
    onBandChanged: (Int, Int) -> Unit
) {
    var spatialMenuExpanded by rememberSaveable { mutableStateOf(false) }
    val spatialModes = listOf(
        "OFF" to "ВЫКЛЮЧЕНО",
        "SYSTEM" to "ANDROID SPATIALIZER · AUTO",
        "STEREO_WIDE" to "iWAY STEREO WIDE"
    )
    val spatialLabel = spatialModes.firstOrNull { it.first == spatialMode }?.second ?: "ВЫКЛЮЧЕНО"
    val presets = listOf("NORMAL", "BASS BOOST", "ROCK", "POP", "JAZZ", "CLASSICAL", "ELECTRONIC", "VOCAL", "TREBLE BOOST")
    val presetLabels = mapOf(
        "NORMAL" to "ОБЫЧНЫЙ",
        "BASS BOOST" to "БАС",
        "ROCK" to "РОК",
        "POP" to "ПОП",
        "JAZZ" to "ДЖАЗ",
        "CLASSICAL" to "КЛАССИКА",
        "ELECTRONIC" to "ЭЛЕКТРОНИКА",
        "VOCAL" to "ВОКАЛ",
        "TREBLE BOOST" to "ВЕРХА"
    )
    Column(
        Modifier.fillMaxSize()
            .background(LocalPlayerDesign.current.backgroundBrush)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        ScreenTitle("ЭКВАЛАЙЗЕР", "НАСТРОЙ ЗВУК iWAY")
        Spacer(Modifier.height(12.dp))
        Text("ЗВУКОВЫЕ ПРОФИЛИ", color = MidGray, fontSize = 10.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(7.dp))
        presets.chunked(3).forEach { presetRow ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                presetRow.forEach { preset ->
                    val selected = selectedPreset == preset
                    Box(
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) White else Panel)
                            .border(1.dp, if (selected) Green else BorderGray, RoundedCornerShape(8.dp))
                            .clickable { onPresetSelected(preset) }
                            .padding(horizontal = 4.dp, vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            presetLabels[preset] ?: preset,
                            color = if (selected) Black else White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp,
                            maxLines = 1,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                repeat(3 - presetRow.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(6.dp))
        }
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("РУЧНАЯ НАСТРОЙКА", color = White, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            Spacer(Modifier.weight(1f))
            Text(if (bands.isEmpty()) "ОЖИДАНИЕ ПЛЕЕРА" else "${bands.size} ПОЛОС", color = MidGray, fontSize = 8.sp)
        }
        Spacer(Modifier.height(5.dp))
        if (bands.isEmpty()) {
            Text("Запусти трек — эквалайзер подключится к аудиосессии плеера.", color = MidGray, fontSize = 10.sp)
        } else {
            Row(
                Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(10.dp))
                    .background(Panel).padding(horizontal = 5.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                bands.forEachIndexed { index, band ->
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("%+.0f".format(band.level / 100f), color = Green, fontSize = 8.sp)
                        Box(
                            Modifier.width(34.dp).height(158.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Slider(
                                value = band.level.toFloat(),
                                onValueChange = { onBandChanged(index, it.toInt()) },
                                valueRange = minimum.toFloat()..maximum.toFloat(),
                                modifier = Modifier.requiredSize(width = 148.dp, height = 30.dp).rotate(270f),
                                colors = SliderDefaults.colors(
                                    thumbColor = Green,
                                    activeTrackColor = Green,
                                    inactiveTrackColor = BorderGray
                                )
                            )
                        }
                        Text(band.frequency, color = MidGray, fontSize = 7.sp, maxLines = 1)
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text("Изменения эквалайзера применяются непосредственно к воспроизводимому звуку.", color = MidGray, fontSize = 9.sp)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Panel)
                    .border(1.dp, BorderGray, RoundedCornerShape(10.dp))
                    .clickable { spatialMenuExpanded = true }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("ПРОСТРАНСТВЕННОЕ ЗВУЧАНИЕ", color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                    Text(spatialLabel, color = if (spatialMode == "OFF") MidGray else Green, fontSize = 9.sp)
                }
                Text("▾", color = White, fontSize = 18.sp)
            }
            DropdownMenu(expanded = spatialMenuExpanded, onDismissRequest = { spatialMenuExpanded = false }) {
                spatialModes.forEach { (mode, label) ->
                    DropdownMenuItem(
                        text = { Text(label, fontSize = 12.sp) },
                        onClick = { onSpatialModeSelected(mode); spatialMenuExpanded = false },
                        trailingIcon = if (spatialMode == mode) ({ Text("✓", color = Green) }) else null
                    )
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            when (spatialMode) {
                "OFF" -> "Системная пространственная обработка и стереорасширение выключены для iWay."
                "STEREO_WIDE" -> "iWay DSP расширяет обычное стерео. Это не системный 3D Spatializer."
                else -> spatialDiagnostics
            },
            color = if (spatialMode == "SYSTEM" && spatialAvailable) Green else MidGray,
            fontSize = 9.sp
        )
        Spacer(Modifier.height(3.dp))
        Text(AudioPipelineDiagnostics.summary(), color = MidGray, fontSize = 8.sp)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun SettingsScreen() {
    var pixelStyle by remember { mutableStateOf(true) }
    var gapless by remember { mutableStateOf(false) }
    var notifications by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalPlayerDesign.current.backgroundBrush)
            .padding(20.dp)
    ) {
        Spacer(Modifier.height(25.dp))

        ScreenTitle("НАСТРОЙКИ", "НАСТРОЙ СВОЙ iWAY")

        Spacer(Modifier.height(25.dp))

        Text(
            "ВНЕШНИЙ ВИД",
            color = MidGray,
            fontSize = 10.sp,
            letterSpacing = 2.sp
        )

        SettingsSwitch("ПИКСЕЛЬНЫЙ СТИЛЬ", pixelStyle) {
            pixelStyle = it
        }

        Divider(color = BorderGray)

        Text(
            "ВОСПРОИЗВЕДЕНИЕ",
            color = MidGray,
            fontSize = 10.sp,
            letterSpacing = 2.sp,
            modifier = Modifier.padding(top = 20.dp)
        )

        SettingsSwitch("ВОСПРОИЗВЕДЕНИЕ БЕЗ ПАУЗ", gapless) {
            gapless = it
        }

        Divider(color = BorderGray)

        Text(
            "УВЕДОМЛЕНИЯ",
            color = MidGray,
            fontSize = 10.sp,
            letterSpacing = 2.sp,
            modifier = Modifier.padding(top = 20.dp)
        )

        SettingsSwitch("УВЕДОМЛЕНИЯ ПЛЕЕРА", notifications) {
            notifications = it
        }

        Divider(color = BorderGray)

        Spacer(Modifier.height(25.dp))

        Text(
            "МУЗЫКАЛЬНЫЙ ПЛЕЕР iWAY",
            color = White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            "ВЕРСИЯ 3.0",
            color = MidGray,
            fontSize = 10.sp,
            letterSpacing = 2.sp
        )

        Text(
            "МУЗЫКА ПО-ТВОЕМУ_",
            color = White,
            fontSize = 11.sp,
            letterSpacing = 3.sp,
            modifier = Modifier.padding(top = 25.dp)
        )
    }
}

@Composable
fun SettingsSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            color = White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.sp,
            modifier = Modifier.weight(1f)
        )

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Black,
                checkedTrackColor = White,
                uncheckedThumbColor = White,
                uncheckedTrackColor = Panel
            )
        )
    }
}

@Composable
fun MiniPlayer(
    track: Track,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onClick: () -> Unit
) {
    val design = LocalPlayerDesign.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .clip(RoundedCornerShape(design.cornerRadius.dp))
            .background(design.panel)
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF000000)),
            contentAlignment = Alignment.Center
        ) {
            Text("♫", color = White, fontSize = 24.sp)
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                color = White,
                fontSize = (12 * design.textScale).sp,
                fontWeight = FontWeight.Normal,
                fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                track.artist,
                color = MidGray,
                fontSize = (10 * design.textScale).sp,
                fontWeight = FontWeight.Normal,
                fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default
            )
        }

        TextButton(onClick = onPlayPause) {
            Text(
                if (isPlaying) "Ⅱ" else "▶",
                color = White,
                fontSize = (22 * design.controlScale).sp
            )
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    number: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isSelected) Panel else Color.Transparent
            )
            .pointerInput(onClick, onLongClick) { detectTapGestures(onTap = { onClick() }, onLongPress = { onLongClick() }) }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            number.toString().padStart(2, '0'),
            color = MidGray,
            fontSize = 11.sp,
            modifier = Modifier.width(32.dp)
        )

        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF202020)),
            contentAlignment = Alignment.Center
        ) {
            Text("♫", color = White, fontSize = 22.sp)
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                color = White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                track.artist,
                color = MidGray,
                fontSize = 10.sp
            )
        }

        if (isSelected) {
            Text("♫", color = White, fontSize = 20.sp)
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
    onSeek: (Long) -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onOpenTools: () -> Unit,
    selectedTab: AppTab,
    onNavigate: (AppTab) -> Unit,
    audioSessionId: Int,
    visualStyle: VisualizerStyle,
    customArtworkUri: String?
) {
    val design = LocalPlayerDesign.current
    val context = LocalContext.current
    var embeddedArtwork by remember(track.uri) { mutableStateOf<Bitmap?>(null) }
    var audioInfo by remember(track.uri) { mutableStateOf<AudioFormatInfo?>(null) }
    LaunchedEffect(track.uri) {
        embeddedArtwork = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, track.uri)
                val bytes = retriever.embeddedPicture
                if (bytes != null) {
                    val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                } else null
            } catch (_: Exception) {
                null
            } finally {
                try { retriever.release() } catch (_: Exception) { }
            }
        }
        audioInfo = withContext(Dispatchers.IO) {
            AudioFormatInspector.read(context, track.uri)
        }
    }
    var showAudioInfo by remember(track.uri) { mutableStateOf(false) }
    val iconTint = design.accent.copy(alpha = design.iconAlpha)
    val mutedTint = design.accent.copy(alpha = design.iconAlpha * 0.62f)
    val progress = if (duration > 0L) (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(design.backgroundBrush)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(42.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("⌄", color = iconTint, fontSize = 30.sp)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "iWΛY",
                color = iconTint,
                fontSize = (22 * design.textScale).sp,
                fontWeight = FontWeight.Normal,
                fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onOpenTools, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("•••", color = iconTint, fontSize = 22.sp) }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape((design.cornerRadius + 8f).dp))
                .background(Color(0xFF050607))
        ) {
            if (visualStyle == VisualizerStyle.RADIAL) {
                AudioReactiveRays(
                    modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = design.visualizerScale; scaleY = design.visualizerScale },
                    sessionId = audioSessionId,
                    isPlaying = isPlaying,
                    style = visualStyle
                )
                if (visualStyle == VisualizerStyle.RADIAL) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("iWΛY", color = design.accent, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                        Text("SOUND IN MOTION", color = design.accent.copy(alpha = 0.62f), fontSize = 8.sp, letterSpacing = 2.5.sp)
                    }
                }
            } else {
                VinylRecord(
                    artworkUri = customArtworkUri,
                    isPlaying = isPlaying,
                    embeddedArtwork = embeddedArtwork,
                    artworkAlpha = design.artworkAlpha,
                    modifier = Modifier.fillMaxSize(0.84f).aspectRatio(1f).align(Alignment.Center)
                        .graphicsLayer { scaleX = design.visualizerScale; scaleY = design.visualizerScale }
                )
            }
            // Circular track progress: a separate Compose layer, independent
            // from the audio visualizer lifecycle.
            Canvas(Modifier.fillMaxSize()) {
                val diameter = size.minDimension * 0.86f
                val stroke = 3.2.dp.toPx()
                val arcSize = Size(diameter, diameter)
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val radius = diameter / 2f
                drawArc(
                    color = design.accent.copy(alpha = 0.13f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                if (progress > 0f) {
                    drawArc(
                        color = design.accent.copy(alpha = 0.16f),
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 13.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = design.accent.copy(alpha = 0.48f),
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = design.accent.copy(alpha = 0.98f),
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.02f),
                        0.62f to Color.Black.copy(alpha = 0.10f),
                        1f to Color.Black.copy(alpha = 0.62f)
                    )
                )
            )
            Text(
                "iWAY / SPATIAL AUDIO",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = (9 * design.textScale).sp,
                letterSpacing = 3.sp,
                fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
            )
            Text(
                "MUSIC YOUR WAY_",
                color = Color.White.copy(alpha = 0.76f),
                fontSize = (9 * design.textScale).sp,
                letterSpacing = 4.sp,
                fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp, max = 68.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (embeddedArtwork != null) {
                Image(
                    bitmap = embeddedArtwork!!.asImageBitmap(),
                    contentDescription = "Album artwork",
                    modifier = Modifier.size(58.dp).clip(RoundedCornerShape(8.dp)).graphicsLayer { alpha = design.artworkAlpha },
                    contentScale = ContentScale.Crop
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.iway_headphones_placeholder),
                    contentDescription = "Track artwork placeholder",
                    modifier = Modifier.size(58.dp).clip(RoundedCornerShape(8.dp)).graphicsLayer { alpha = design.artworkAlpha },
                    contentScale = ContentScale.Crop
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    track.title,
                    color = iconTint,
                    fontSize = (17 * design.textScale).sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    track.artist,
                    color = mutedTint,
                    fontSize = (12 * design.textScale).sp,
                    fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onToggleFavorite, contentPadding = PaddingValues(horizontal = 5.dp)) {
                Text(if (isFavorite) "★" else "☆", color = iconTint, fontSize = 25.sp)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(design.panel.copy(alpha = design.buttonAlpha))
                    .clickable { showAudioInfo = !showAudioInfo }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    (audioInfo?.format ?: track.uri.lastPathSegment?.substringAfterLast('.', "")?.uppercase()?.takeIf { it.isNotBlank() } ?: "AUDIO") +
                        if (audioInfo?.lossless == true) " • LOSSLESS" else "",
                    color = mutedTint,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp
                )
            }
        }

        if (showAudioInfo && audioInfo != null) {
            AudioInfoPanel(info = audioInfo!!, accent = iconTint, muted = mutedTint, panel = design.panel)
        }

        Spacer(Modifier.height(7.dp))

        Canvas(
            Modifier.fillMaxWidth().height(20.dp)
                .pointerInput(duration) {
                    detectTapGestures { point ->
                        if (duration > 0L && size.width > 0) {
                            onSeek((duration * (point.x / size.width).coerceIn(0f, 1f)).toLong())
                        }
                    }
                }
                .pointerInput(duration) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        if (duration > 0L && size.width > 0) {
                            onSeek((duration * (change.position.x / size.width).coerceIn(0f, 1f)).toLong())
                        }
                    }
                }
        ) {
            val y = size.height / 2f
            drawLine(
                color = design.accent.copy(alpha = design.progressAlpha * 0.24f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = design.accent.copy(alpha = design.progressAlpha),
                start = Offset(0f, y),
                end = Offset(size.width * progress, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = design.accent.copy(alpha = design.progressAlpha),
                radius = 5.dp.toPx(),
                center = Offset(size.width * progress, y)
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(currentPosition), color = mutedTint, fontSize = (11 * design.textScale).sp, fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default)
            Text(formatTime(duration), color = mutedTint, fontSize = (11 * design.textScale).sp, fontFamily = if (design.pixelFont) PixelFont else FontFamily.Default)
        }

        Spacer(Modifier.height(5.dp))

        Row(
            modifier = Modifier.fillMaxWidth().height(84.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerTransportControl(design.controlStyle, "PREVIOUS", isPlaying, design, iconTint, onPrevious)
            PlayerTransportControl(design.controlStyle, "PLAY", isPlaying, design, iconTint, onPlayPause)
            PlayerTransportControl(design.controlStyle, "NEXT", isPlaying, design, iconTint, onNext)
        }

        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(design.accent.copy(alpha = 0.22f)))
        Row(
            modifier = Modifier.fillMaxWidth().height(62.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple(AppTab.HOME, "HOME", Icons.Filled.Home),
                Triple(AppTab.LIBRARY, "LIBRARY", Icons.Filled.LibraryMusic),
                Triple(AppTab.PRESETS, "AUDIO", Icons.Filled.Tune),
                Triple(AppTab.THEMES, "THEME", Icons.Filled.Tune),
                Triple(AppTab.SETTINGS, "STUDIO", Icons.Filled.Settings)
            ).forEach { (tab, label, icon) ->
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight().clickable { onNavigate(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = design.accent.copy(alpha = if (selectedTab == tab) design.iconAlpha else design.iconAlpha * 0.55f),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        label,
                        color = design.accent.copy(alpha = if (selectedTab == tab) design.iconAlpha else design.iconAlpha * 0.55f),
                        fontSize = 7.sp,
                        letterSpacing = 1.sp
                    )
                }
            }
        }
    }
}


@Composable
private fun PlayerTransportControl(
    style: String,
    action: String,
    isPlaying: Boolean,
    design: PlayerDesign,
    iconTint: Color,
    onClick: () -> Unit
) {
    val central = action == "PLAY"
    val futuristic = style == "FUTURISTIC"
    val signature = style == "IWAY_SIGNATURE"
    val shape = if (futuristic) CutCornerShape(13.dp) else CircleShape
    val size = (if (central) 72f else 52f) * design.controlScale
    val outline = design.accent.copy(alpha = if (futuristic) 0.95f else 0.72f)
    val symbol = when (action) {
        "PREVIOUS" -> if (futuristic) "◀◀" else "◂"
        "NEXT" -> if (futuristic) "▶▶" else "▸"
        else -> if (isPlaying) "Ⅱ" else "▶"
    }
    Box(
        modifier = Modifier.size(size.dp)
            .clip(shape)
            .background(
                when {
                    futuristic -> Brush.linearGradient(listOf(Color(0xFF101A28), Color(0xFF05080D)))
                    signature -> Brush.linearGradient(listOf(Color(0xFF44484E), Color(0xFF111317), Color(0xFF30343A)))
                    else -> Brush.linearGradient(listOf(Color(0x33FFFFFF), Color(0x11FFFFFF)))
                }
            )
            .border(if (central) 2.dp else 1.dp, outline, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (signature && central) {
            Box(
                Modifier.fillMaxSize(0.82f).border(2.dp, outline.copy(alpha = 0.55f), CircleShape)
                    .padding(5.dp).border(1.dp, outline.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(symbol, color = iconTint, fontSize = (27 * design.controlScale).sp)
            }
        } else {
            Text(
                symbol,
                color = iconTint,
                fontSize = (if (central) 28 else 22) .times(design.controlScale).sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun PlayerToolsDialog(
    shuffleEnabled: Boolean,
    repeatMode: Int,
    playbackSpeed: Float,
    sleepTimerMinutes: Int,
    onShuffleChange: (Boolean) -> Unit,
    onRepeatChange: (Int) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val repeatLabel = when (repeatMode) {
        Player.REPEAT_MODE_ONE -> "ОДИН ТРЕК"
        Player.REPEAT_MODE_ALL -> "ВСЁ ПО КРУГУ"
        else -> "ВЫКЛЮЧЕН"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF151515),
        title = { Text("УПРАВЛЕНИЕ iWΛY", color = Color.White, letterSpacing = 2.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("СЛУЧАЙНЫЙ ПОРЯДОК", color = Color.White, fontSize = 11.sp)
                        Text("Перемешать очередь", color = MidGray, fontSize = 9.sp)
                    }
                    Switch(checked = shuffleEnabled, onCheckedChange = onShuffleChange)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ПОВТОР", color = Color.White, fontSize = 11.sp)
                        Text(repeatLabel, color = Green, fontSize = 9.sp)
                    }
                    TextButton(onClick = {
                        onRepeatChange(when (repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        })
                    }) { Text("ИЗМЕНИТЬ", color = Green) }
                }
                Text("СКОРОСТЬ ВОСПРОИЗВЕДЕНИЯ", color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                        val selected = playbackSpeed == speed
                        TextButton(
                            onClick = { onSpeedChange(speed) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) { Text("${speed}x", color = if (selected) Green else MidGray, fontSize = 10.sp) }
                    }
                }
                Divider(color = BorderGray)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ТАЙМЕР СНА", color = Color.White, fontSize = 11.sp)
                        Text(
                            if (sleepTimerMinutes > 0) "ОСТАЛОСЬ: $sleepTimerMinutes МИН." else "ОСТАНОВИТЬ МУЗЫКУ ПО ТАЙМЕРУ",
                            color = MidGray,
                            fontSize = 9.sp
                        )
                    }
                    if (sleepTimerMinutes > 0) {
                        TextButton(onClick = onCancelSleepTimer) { Text("ОТМЕНА", color = Color(0xFFFF7777)) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(15, 30, 45, 60, 90).forEach { minutes ->
                        TextButton(
                            onClick = { onSleepTimer(minutes) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 0.dp)
                        ) { Text("$minutes", color = Green, fontSize = 10.sp) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("ГОТОВО", color = Green) } }
    )
}

fun formatTime(milliseconds: Long): String {
    val totalSeconds =
        (milliseconds / 1000).coerceAtLeast(0L)

    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60

    return "%d:%02d".format(minutes, seconds)
}
