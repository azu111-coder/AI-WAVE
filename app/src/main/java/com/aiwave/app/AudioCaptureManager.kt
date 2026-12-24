package com.aiwave.app

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Receives PCM analysis frames from iWay's own Media3 playback pipeline. */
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
        // PcmAudioProcessor creates a fresh frame and never mutates it after publish.
        // Deliver synchronously without allocating a snapshot list or cloned arrays.
        listeners.forEach { (id, listener) ->
            if (listenerSessions[id] == sessionId) {
                try { listener.onAudioData(waveform, fft) }
                catch (_: Exception) { /* Analysis must never interrupt playback. */ }
            }
        }
    }
}
