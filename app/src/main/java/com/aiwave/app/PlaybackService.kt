package com.aiwave.app

import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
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
    private var virtualizer: Virtualizer? = null
    private var attachedSessionId: Int = 0
    @Volatile var isAvailable: Boolean = false; private set
    @Volatile var engineName: String = "iWay Stereo DSP"; private set
    @Volatile var diagnosticSummary: String = "Аудиосессия ещё не подключена."; private set

    fun attach(sessionId: Int) {
        if (sessionId <= 0) { diagnosticSummary = "Нет активной аудиосессии."; return }
        if (sessionId == attachedSessionId && isAvailable) return
        release()
        attachedSessionId = sessionId
        try {
            virtualizer = Virtualizer(0, sessionId)
            val effect = virtualizer!!
            if (!effect.hasControl()) {
                try { effect.release() } catch (_: Exception) { }
                virtualizer = null
                engineName = "iWay Stereo DSP"
                diagnosticSummary = "Virtualizer создан, но управление не передано приложению. Используется DSP."
            } else {
                engineName = "Android Virtualizer"
                diagnosticSummary = "Virtualizer создан; проверяем фактическую виртуализацию."
            }
            isAvailable = true
        } catch (e: Exception) {
            virtualizer = null
            engineName = "iWay Stereo DSP"
            diagnosticSummary = "Системный Virtualizer недоступен: " + e.javaClass.simpleName + ". Используется DSP."
            isAvailable = true
        }
    }

    fun applyMode(mode: String): Boolean {
        if (attachedSessionId <= 0) return false
        val effect = virtualizer
        if (effect == null) {
            AudioSpatialDsp.setMode(mode)
            engineName = "iWay Stereo DSP"
            diagnosticSummary = if (mode == "OFF") "DSP выключен." else "DSP активен: стереорасширение включено."
            isAvailable = true
            return true
        }
        return try {
            if (!effect.hasControl()) {
                try { effect.release() } catch (_: Exception) { }
                virtualizer = null
                AudioSpatialDsp.setMode(mode)
                engineName = "iWay Stereo DSP"
                diagnosticSummary = "Нет управления системным эффектом; активирован DSP."
                isAvailable = true
                return true
            }
            val strength = when (mode) { "NATURAL" -> 250; "WIDE" -> 500; "SURROUND" -> 750; else -> 0 }
            if (strength == 0) {
                effect.enabled = false
                AudioSpatialDsp.setMode("OFF")
                engineName = "Android Virtualizer"
                diagnosticSummary = "Системный Virtualizer выключен; DSP выключен."
            } else if (effect.strengthSupported) {
                effect.setStrength(strength.toShort())
                effect.enabled = true
                val activeMode = if (android.os.Build.VERSION.SDK_INT >= 21) effect.virtualizationMode else 0
                if (activeMode == Virtualizer.VIRTUALIZATION_MODE_OFF) {
                    effect.enabled = false
                    AudioSpatialDsp.setMode(mode)
                    engineName = "iWay Stereo DSP"
                    diagnosticSummary = "Android сообщает MODE_OFF: системная виртуализация не действует на текущем выходе. Работает DSP."
                } else {
                    AudioSpatialDsp.setMode("OFF")
                    engineName = when (activeMode) {
                        Virtualizer.VIRTUALIZATION_MODE_BINAURAL -> "Android Virtualizer · BINAURAL"
                        Virtualizer.VIRTUALIZATION_MODE_TRANSAURAL -> "Android Virtualizer · SPEAKER"
                        else -> "Android Virtualizer · ACTIVE"
                    }
                    val actualStrength = runCatching { effect.roundedStrength.toInt() }.getOrNull()
                    diagnosticSummary = "Системная виртуализация активна; mode=" + activeMode + ", strength=" + actualStrength + "/1000."
                }
            } else {
                effect.enabled = false
                AudioSpatialDsp.setMode(mode)
                engineName = "iWay Stereo DSP"
                diagnosticSummary = "Системный эффект не регулирует силу; работает DSP."
            }
            isAvailable = true
            true
        } catch (e: Exception) {
            try { effect.release() } catch (_: Exception) { }
            virtualizer = null
            AudioSpatialDsp.setMode(mode)
            engineName = "iWay Stereo DSP"
            diagnosticSummary = "Ошибка системного эффекта: " + e.javaClass.simpleName + "; включён DSP."
            isAvailable = true
            true
        }
    }

    fun refreshDiagnostics() {
        val effect = virtualizer ?: return
        diagnosticSummary = try {
            val control = effect.hasControl()
            val enabled = effect.enabled
            val adjustable = effect.strengthSupported
            val strength = runCatching { effect.roundedStrength.toInt() }.getOrNull()
            val mode = if (android.os.Build.VERSION.SDK_INT >= 21) effect.virtualizationMode else -1
            "session=" + attachedSessionId + " · control=" + control + " · enabled=" + enabled + " · strength=" + strength + "/1000 · mode=" + mode + " · adjustable=" + adjustable
        } catch (e: Exception) { "Ошибка проверки Virtualizer: " + e.javaClass.simpleName }
    }

    fun release() {
        try { virtualizer?.release() } catch (_: Exception) { }
        virtualizer = null
        attachedSessionId = 0
        AudioSpatialDsp.setMode("OFF")
        engineName = "iWay Stereo DSP"
        diagnosticSummary = "Аудиосессия отключена."
        isAvailable = false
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
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        AudioSessionBridge.sessionId = player.audioSessionId
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioSessionBridge.sessionId = audioSessionId
                if (audioSessionId > 0) {
                    AudioEqualizer.attach(audioSessionId)
                    AudioSpatialSound.attach(audioSessionId)
                }
            }
        })

        try {
            val sessionId = player.audioSessionId
            if (sessionId > 0) {
                AudioEqualizer.attach(sessionId)
                AudioSpatialSound.attach(sessionId)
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
