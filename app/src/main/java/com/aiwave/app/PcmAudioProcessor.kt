package com.aiwave.app

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Transparent PCM tap: observes decoded audio and forwards the original bytes unchanged.
 * It does not request or access microphone input.
 */
@androidx.media3.common.util.UnstableApi
class PcmAudioProcessor : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        inputAudioFormat

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        val copy = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val basePosition = copy.position()

        // Analysis is deliberately isolated: even an FFT problem cannot interrupt audio.
        try {
            if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount > 0) {
                val channels = inputAudioFormat.channelCount
                val frames = size / (2 * channels)
                if (frames >= WINDOW_SIZE) {
                    val real = DoubleArray(WINDOW_SIZE)
                    val imaginary = DoubleArray(WINDOW_SIZE)
                    val waveform = ByteArray(WINDOW_SIZE)
                    val step = frames.toDouble() / WINDOW_SIZE
                    for (i in 0 until WINDOW_SIZE) {
                        val frame = (i * step).toInt().coerceAtMost(frames - 1)
                        var mono = 0
                        for (channel in 0 until channels) {
                            mono += copy.getShort(basePosition + (frame * channels + channel) * 2).toInt()
                        }
                        mono /= channels
                        waveform[i] = (mono shr 8).toByte()
                        val window = 0.5 - 0.5 * cos(2.0 * PI * i / (WINDOW_SIZE - 1))
                        real[i] = (mono / 32768.0) * window
                    }
                    fft(real, imaginary)
                    val spectrum = ByteArray(128)
                    for (bin in 0 until 64) {
                        spectrum[bin * 2] = (real[bin] * 2.0).toInt().coerceIn(-127, 127).toByte()
                        spectrum[bin * 2 + 1] = (imaginary[bin] * 2.0).toInt().coerceIn(-127, 127).toByte()
                    }
                    AudioCaptureManager.publish(AudioSessionBridge.sessionId, waveform, spectrum)
                }
            }
        } catch (_: Exception) { /* Continue with the untouched audio buffer. */ }

        // Critical: pass the exact original PCM data through to Media3's normal sink.
        val output = replaceOutputBuffer(size)
        output.put(inputBuffer)
        output.flip()
    }

    private fun fft(real: DoubleArray, imaginary: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val r = real[i]; real[i] = real[j]; real[j] = r
                val im = imaginary[i]; imaginary[i] = imaginary[j]; imaginary[j] = im
            }
        }
        var length = 2
        while (length <= n) {
            val angle = -2.0 * PI / length
            val wLenR = cos(angle); val wLenI = sin(angle)
            var start = 0
            while (start < n) {
                var wr = 1.0; var wi = 0.0
                for (k in 0 until length / 2) {
                    val even = start + k
                    val odd = even + length / 2
                    val tr = real[odd] * wr - imaginary[odd] * wi
                    val ti = real[odd] * wi + imaginary[odd] * wr
                    real[odd] = real[even] - tr
                    imaginary[odd] = imaginary[even] - ti
                    real[even] += tr
                    imaginary[even] += ti
                    val nextWr = wr * wLenR - wi * wLenI
                    wi = wr * wLenI + wi * wLenR
                    wr = nextWr
                }
                start += length
            }
            length = length shl 1
        }
    }

    companion object { private const val WINDOW_SIZE = 256 }
}
