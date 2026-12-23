package com.aiwave.app.visualizer

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Receives analysis frames directly from iWay's Media3 PCM audio processor.
 * It does not open a microphone or attach Android's permission-gated Visualizer.
 */
object AudioCaptureManager {
    fun interface Listener { fun onAudioData(waveform: ByteArray?, fft: ByteArray?) }

    private val nextId = AtomicLong(1L)
    private val listeners = ConcurrentHashMap<Long, Listener>()
    private val listenerSessions = ConcurrentHashMap<Long, Int>()

    fun subscribe(sessionId: Int, listener: Listener): Long? {
        if (sessionId <= 0) return null
        val id = nextId.getAndIncrement()
        listeners[id] = listener
        listenerSessions[id] = sessionId
        return id
    }

    fun unsubscribe(id: Long) {
        listenerSessions.remove(id)
        listeners.remove(id)
    }

    internal fun publish(sessionId: Int, waveform: ByteArray?, fft: ByteArray?) {
        if (sessionId <= 0) return
        listeners.entries.toList().forEach { (id, listener) ->
            if (listenerSessions[id] == sessionId) {
                try {
                    listener.onAudioData(waveform?.clone(), fft?.clone())
                } catch (_: Exception) {
                    // Visual output must never interrupt playback.
                }
            }
        }
    }
}
