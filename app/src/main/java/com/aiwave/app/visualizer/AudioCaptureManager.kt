package com.aiwave.app.visualizer

import android.media.audiofx.Visualizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** One process-wide Android Visualizer shared by every iWay visual surface. */
@Suppress("DEPRECATION")
object AudioCaptureManager {
    fun interface Listener { fun onAudioData(waveform: ByteArray?, fft: ByteArray?) }

    private val lock = Any()
    private val nextId = AtomicLong(1L)
    private val listeners = ConcurrentHashMap<Long, Listener>()
    private var visualizer: Visualizer? = null
    private var activeSessionId = 0

    fun subscribe(sessionId: Int, listener: Listener): Long? {
        if (sessionId <= 0) return null
        synchronized(lock) {
            val id = nextId.getAndIncrement()
            listeners[id] = listener
            if (activeSessionId != sessionId || visualizer == null) {
                releaseLocked()
                if (!startLocked(sessionId)) {
                    listeners.remove(id)
                    return null
                }
            }
            return id
        }
    }

    fun unsubscribe(id: Long) {
        synchronized(lock) {
            listeners.remove(id)
            if (listeners.isEmpty()) releaseLocked()
        }
    }

    private fun startLocked(sessionId: Int): Boolean = try {
        val effect = Visualizer(sessionId)
        effect.captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
        val rate = (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(1)
        effect.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
            override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                val data = waveform?.clone() ?: return
                listeners.values.toList().forEach { it.onAudioData(data, null) }
            }
            override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                val data = fft?.clone() ?: return
                listeners.values.toList().forEach { it.onAudioData(null, data) }
            }
        }, rate, true, true)
        effect.enabled = true
        visualizer = effect
        activeSessionId = sessionId
        true
    } catch (_: Exception) {
        releaseLocked()
        false
    }

    private fun releaseLocked() {
        try { visualizer?.enabled = false; visualizer?.release() } catch (_: Exception) { }
        visualizer = null
        activeSessionId = 0
    }
}
