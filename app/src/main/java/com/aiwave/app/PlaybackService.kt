package com.aiwave.app

import android.media.audiofx.Equalizer
import android.content.Context
import android.media.AudioManager
import android.media.AudioFormat as PlatformAudioFormat
import android.media.Spatializer
import android.os.Build
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

object AudioSessionBridge {
    @Volatile var sessionId: Int = 0
}

data class EqualizerBand(val frequency: String, val level: Int)

object AudioEqualizer {

    private var equalizer: Equalizer? = null
    private var attachedSessionId: Int = 0

    var isAvailable = false
        private set

    fun attach(sessionId: Int) {
        if (sessionId <= 0) return
        if (sessionId == attachedSessionId && equalizer != null) return

        release()
        try {
            equalizer = Equalizer(0, sessionId).apply { enabled = true }
            attachedSessionId = sessionId
            isAvailable = true
        } catch (_: Exception) {
            equalizer = null
            attachedSessionId = 0
            isAvailable = false
        }
    }

    fun applyPreset(name: String): Boolean {
        val eq = equalizer ?: return false
        return try {
            val range = eq.bandLevelRange
            val minimum = range[0].toInt()
            val maximum = range[1].toInt()
            for (i in 0 until eq.numberOfBands.toInt()) {
                val frequency = eq.getCenterFreq(i.toShort()) / 1000f
                val gain = when (name) {
                    "BASS BOOST" -> if (frequency < 250) 6f else if (frequency < 500) 3f else 0f
                    "ROCK" -> if (frequency < 200 || frequency > 4000) 4f else 0f
                    "POP" -> if (frequency < 150 || frequency > 5000) 3f else 0f
                    "JAZZ" -> if (frequency < 150 || frequency > 6000) 2f else 0f
                    "CLASSICAL" -> if (frequency < 100 || frequency > 8000) 2f else 0f
                    "ELECTRONIC" -> if (frequency < 250 || frequency > 5000) 5f else if (frequency in 500f..2000f) -2f else 0f
                    "VOCAL" -> if (frequency in 500f..3000f) 4f else 0f
                    "TREBLE BOOST" -> if (frequency > 3000) 6f else 0f
                    else -> 0f
                }
                eq.setBandLevel(i.toShort(), (gain * 100).toInt().coerceIn(minimum, maximum).toShort())
            }
            true
        } catch (_: Exception) { false }
    }

    fun bandRange(): IntRange {
        val range = equalizer?.bandLevelRange ?: return -1200..1200
        return range[0].toInt()..range[1].toInt()
    }

    fun bands(): List<EqualizerBand> {
        val eq = equalizer ?: return emptyList()
        return try {
            (0 until eq.numberOfBands.toInt()).map { index ->
                val hz = eq.getCenterFreq(index.toShort()) / 1000
                val label = if (hz >= 1000) "${hz / 1000f} kHz" else "$hz Hz"
                EqualizerBand(label, eq.getBandLevel(index.toShort()).toInt())
            }
        } catch (_: Exception) { emptyList() }
    }

    fun setBandLevel(index: Int, level: Int): Boolean {
        val eq = equalizer ?: return false
        return try {
            if (index !in 0 until eq.numberOfBands.toInt()) return false
            val range = eq.bandLevelRange
            eq.setBandLevel(index.toShort(), level.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
            true
        } catch (_: Exception) { false }
    }

    fun setEnabled(enabled: Boolean) {
        try { equalizer?.enabled = enabled } catch (_: Exception) { }
    }

    fun release() {
        try { equalizer?.release() } catch (_: Exception) { }
        equalizer = null
        attachedSessionId = 0
        isAvailable = false
    }
}


/**
 * Session-bound stereo virtualizer. This is a best-effort device audio effect:
 * availability and audible strength depend on the Android audio implementation.
 */
object AudioSpatialSound {
    @Volatile var isSupported: Boolean = false; private set
    @Volatile var isAvailable: Boolean = false; private set
    @Volatile var isEnabled: Boolean = false; private set
    @Volatile var headTrackerAvailable: Boolean = false; private set
    @Volatile var engineName: String = "Android Spatializer"; private set
    @Volatile var diagnosticSummary: String = "Spatializer ещё не проверен."; private set
    private var spatializer: Spatializer? = null
    private var stateListener: Spatializer.OnSpatializerStateChangedListener? = null
    @Volatile private var selectedMode: String = "SYSTEM"

    fun initialize(context: Context) {
        if (Build.VERSION.SDK_INT < 32) {
            isSupported = false; isAvailable = false; isEnabled = false
            diagnosticSummary = "Android Spatializer требует API 32+. Для стереотреков работает резервное расширение iWay DSP."
            return
        }
        if (spatializer != null) { refresh(); return }
        try {
            val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val instance = manager.spatializer
            spatializer = instance
            stateListener = object : Spatializer.OnSpatializerStateChangedListener {
                override fun onSpatializerEnabledChanged(spatializer: Spatializer, enabled: Boolean) = refresh()
                override fun onSpatializerAvailableChanged(spatializer: Spatializer, available: Boolean) = refresh()
            }
            instance.addOnSpatializerStateChangedListener(context.mainExecutor, stateListener!!)
            refresh()
        } catch (e: Exception) {
            spatializer = null
            isSupported = false; isAvailable = false; isEnabled = false
            diagnosticSummary = "Не удалось получить Android Spatializer: " + e.javaClass.simpleName
        }
    }

    fun buildAudioAttributes(mode: String): AudioAttributes = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setSpatializationBehavior(
            if (mode == "SYSTEM") C.SPATIALIZATION_BEHAVIOR_AUTO
            else C.SPATIALIZATION_BEHAVIOR_NEVER
        )
        .build()

    fun applyMode(mode: String): Boolean {
        selectedMode = mode
        refresh()
        return true
    }

    fun refresh() {
        val channelsNow = AudioPipelineDiagnostics.inputChannels
        AudioSpatialDsp.setMode(
            when (selectedMode) {
                "STEREO_WIDE" -> "STEREO_WIDE"
                "SYSTEM" -> if (channelsNow in 0..2) "NATURAL" else "OFF"
                else -> "OFF"
            }
        )
        if (Build.VERSION.SDK_INT < 32) {
            isSupported = false; isAvailable = false; isEnabled = false
            engineName = "iWay DSP fallback"
            diagnosticSummary = "Системный Spatializer недоступен на этой версии Android."
            return
        }
        val sp = spatializer ?: run { isSupported = false; isAvailable = false; isEnabled = false; diagnosticSummary = "Android Spatializer не инициализирован; доступен резервный DSP для стерео."; return }
        try {
            val level = sp.immersiveAudioLevel
            isSupported = level != Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE
            isAvailable = sp.isAvailable
            isEnabled = sp.isEnabled
            headTrackerAvailable = if (Build.VERSION.SDK_INT >= 33) sp.isHeadTrackerAvailable else false
            val channels = AudioPipelineDiagnostics.inputChannels
            val sampleRate = AudioPipelineDiagnostics.sampleRate.takeIf { it > 0 } ?: 48000
            val mask = when (channels) {
                6 -> PlatformAudioFormat.CHANNEL_OUT_5POINT1
                8 -> PlatformAudioFormat.CHANNEL_OUT_7POINT1_SURROUND
                else -> null
            }
            val multichannelCompatible = if (mask != null) {
                val attrs = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setSpatializationBehavior(android.media.AudioAttributes.SPATIALIZATION_BEHAVIOR_AUTO)
                    .build()
                val format = PlatformAudioFormat.Builder()
                    .setEncoding(PlatformAudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(mask)
                    .build()
                sp.canBeSpatialized(attrs, format)
            } else false
            engineName = "Android Spatializer"
            val supportText = when (level) {
                Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL -> "multichannel"
                Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_OTHER -> "limited"
                else -> "none"
            }
            val streamText = when (channels) {
                1 -> "текущий поток mono: не пространственный"
                2 -> "текущий поток stereo: нативный Spatializer обычно не обрабатывает стерео; включён мягкий iWay DSP fallback"
                6, 8 -> "текущий поток ${channels}ch; canBeSpatialized=${multichannelCompatible}"
                in 3..32 -> "текущий поток ${channels}ch; требуется проверка канальной маски устройства"
                else -> "ожидание формата текущего трека"
            }
            diagnosticSummary = "support=${supportText} · enabled=${isEnabled} · routeAvailable=${isAvailable} · ${streamText} · headTracking=${headTrackerAvailable}"
        } catch (e: Exception) {
            diagnosticSummary = "Ошибка проверки Spatializer: " + e.javaClass.simpleName
            isAvailable = false
        }
    }

    fun release() {
        try {
            val sp = spatializer
            val listener = stateListener
            if (sp != null && listener != null && Build.VERSION.SDK_INT >= 32) sp.removeOnSpatializerStateChangedListener(listener)
        } catch (_: Exception) { }
        spatializer = null; stateListener = null
        isSupported = false; isAvailable = false; isEnabled = false; headTrackerAvailable = false
        AudioSpatialDsp.setMode("OFF")
        selectedMode = "OFF"
        diagnosticSummary = "Spatializer отключён."
    }
}
@UnstableApi
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        // Follow the proven Media3 pattern: one persistent processor instance,
        // standard DefaultAudioSink, decoder fallback, and normal media audio focus.
        val pcmObserver = PcmAudioProcessor()
        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf<AudioProcessor>(pcmObserver))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }.setEnableDecoderFallback(true)

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        AudioSpatialSound.initialize(this)
        AudioSessionBridge.sessionId = player.audioSessionId
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioSessionBridge.sessionId = audioSessionId
                if (audioSessionId > 0) {
                    AudioEqualizer.attach(audioSessionId)
                }
            }
        })

        try {
            val sessionId = player.audioSessionId
            if (sessionId > 0) {
                AudioEqualizer.attach(sessionId)
            }
        } catch (_: Exception) {
            // Playback continues even when the device has no compatible equalizer.
        }

        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.let { session ->
            AudioEqualizer.release()
            AudioSpatialSound.release()
            AudioSessionBridge.sessionId = 0
            session.player.release()
            session.release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
