
package com.aiwave.app.visualizer

import android.media.audiofx.Visualizer

@Suppress("DEPRECATION")
class VisualizerEngine {

    interface Listener {
        fun onAudioData(
            waveform: ByteArray?,
            fft: ByteArray?
        )
    }

    private var visualizer: Visualizer? = null

    var isRunning: Boolean = false
        private set

    fun start(
        sessionId: Int,
        listener: Listener
    ): Boolean {

        stop()

        if (sessionId <= 0) {
            return false
        }

        return try {

            val engine = Visualizer(sessionId)

            val captureRange =
                Visualizer.getCaptureSizeRange()

            engine.captureSize = captureRange[1]

            val captureRate =
                Visualizer.getMaxCaptureRate() / 2

            engine.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {

                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) {
                        listener.onAudioData(
                            waveform?.clone(),
                            null
                        )
                    }

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int
                    ) {
                        listener.onAudioData(
                            null,
                            fft?.clone()
                        )
                    }
                },
                captureRate,
                true,
                true
            )

            engine.enabled = true

            visualizer = engine
            isRunning = true

            true

        } catch (_: Exception) {

            stop()
            false
        }
    }

    fun stop() {

        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Exception) {
        }

        visualizer = null
        isRunning = false
    }

    fun release() {
        stop()
    }
}
