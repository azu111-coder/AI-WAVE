package com.aiwave.app.visualizer

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * In-process fan-out for PCM analysis produced by iWay's Media3 playback pipeline.
 * No Android microphone or global audio-capture API is used.
 */
object AudioCaptureManager {
    fun interface Listener { fun onAudioData(waveform: ByteArray?, fft: ByteArray?) }

    private val nextId = AtomicLong(1L)
    private val listeners = ConcurrentHashMap<Long, Listener>()

    fun subscribe(sessionId: Int, listener: Listener): Long? {
        if (sessionId <= 0) return null
        val id = nextId.getAndIncrement()
        listeners[id] = listener
        return id
    }

    fun unsubscribe(id: Long) {
        listeners.remove(id)
    }

    internal fun publish(waveform: ByteArray, fft: ByteArray) {
        if (listeners.isEmpty()) return
        listeners.values.toList().forEach { listener ->
            try {
                listener.onAudioData(waveform.clone(), fft.clone())
            } catch (_: Exception) {
                // A visual surface must never interrupt audio playback.
            }
        }
    }
}
