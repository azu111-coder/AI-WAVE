package com.aiwave.app.visualizer

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Captures the active Media3 audio session with Android's playback Visualizer
 * effect and fans FFT frames out to the Compose/GL visualizer surfaces.
 * No microphone stream is opened and no audio is stored or transmitted.
 */
object AudioCaptureManager {
    fun interface Listener { fun onAudioData(waveform: ByteArray?, fft: ByteArray?) }

    private val lock = Any()
    private val nextId = AtomicLong(1L)
    private val listeners = ConcurrentHashMap<Long, Listener>()
    private val listenerSessions = ConcurrentHashMap<Long, Int>()
    private val engines = mutableMapOf<Int, VisualizerEngine>()

    fun subscribe(sessionId: Int, listener: Listener): Long? {
        if (sessionId <= 0) return null

        synchronized(lock) {
            val id = nextId.getAndIncrement()
            listeners[id] = listener
            listenerSessions[id] = sessionId

            if (engines[sessionId] == null) {
                val engine = VisualizerEngine()
                val started = engine.start(sessionId, object : VisualizerEngine.Listener {
                    override fun onAudioData(waveform: ByteArray?, fft: ByteArray?) {
                        publish(sessionId, waveform, fft)
                    }
                })
                if (!started) {
                    listeners.remove(id)
                    listenerSessions.remove(id)
                    engine.release()
                    return null
                }
                engines[sessionId] = engine
            }
            return id
        }
    }

    fun unsubscribe(id: Long) {
        synchronized(lock) {
            val sessionId = listenerSessions.remove(id) ?: return
            listeners.remove(id)
            if (listenerSessions.values.none { it == sessionId }) {
                engines.remove(sessionId)?.release()
            }
        }
    }

    internal fun publish(sessionId: Int, waveform: ByteArray?, fft: ByteArray?) {
        listeners.entries.toList().forEach { (id, listener) ->
            if (listenerSessions[id] == sessionId) {
                try {
                    listener.onAudioData(waveform?.clone(), fft?.clone())
                } catch (_: Exception) {
                    // A visual surface must never interrupt audio playback.
                }
            }
        }
    }
}
