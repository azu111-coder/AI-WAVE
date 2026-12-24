package com.aiwave.app

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pass-through Media3 PCM tap.
 *
 * The exact decoded PCM buffer is forwarded unchanged to AudioTrack. A duplicate
 * is inspected for FFT data, so visualization cannot alter playback, channel
 * layout, sample format, or sample values. No microphone or Android Visualizer API.
 */
@UnstableApi
class PcmAudioProcessor : BaseAudioProcessor() {

    private var sampleRate = 0
    private var channelCount = 0
    private var encoding = C.ENCODING_PCM_16BIT

    private val real = DoubleArray(FFT_SIZE)
    private val imaginary = DoubleArray(FFT_SIZE)
    private val samples = FloatArray(FFT_SIZE)
    private val waveform = ByteArray(FFT_SIZE)
    private val spectrum = ByteArray(FFT_SIZE * 2)
    private var writeIndex = 0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount !in 1..8 ||
            (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
             inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT)
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }

        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        // Crucial: return the original format. This processor is a tap, not a
        // converter, and therefore leaves Media3's normal audio output untouched.
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val bytesPerFrame = bytesPerSample * channelCount
        val analysisBuffer = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val start = analysisBuffer.position()
        val frameCount = analysisBuffer.remaining() / bytesPerFrame

        try {
            for (frame in 0 until frameCount) {
                val frameOffset = start + frame * bytesPerFrame
                var mono = 0f
                for (channel in 0 until channelCount) {
                    mono += readSample(analysisBuffer, frameOffset + channel * bytesPerSample)
                }
                mono = (mono / channelCount).coerceIn(-1f, 1f)

                samples[writeIndex] = mono
                waveform[writeIndex] = (mono * 127f).toInt().coerceIn(-127, 127).toByte()
                writeIndex++

                if (writeIndex == FFT_SIZE) {
                    writeIndex = 0
                    publishSpectrum()
                }
            }
        } catch (_: Exception) {
            // Analysis is best-effort; never interrupt the audio output path.
        }

        val output = replaceOutputBuffer(inputBuffer.remaining())
        output.put(inputBuffer)
        output.flip()
    }

    private fun readSample(buffer: ByteBuffer, offset: Int): Float {
        return if (encoding == C.ENCODING_PCM_FLOAT) {
            buffer.getFloat(offset)
        } else {
            buffer.getShort(offset).toFloat() / 32768f
        }
    }

    private fun publishSpectrum() {
        for (i in 0 until FFT_SIZE) {
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))
            real[i] = samples[i].toDouble() * window
            imaginary[i] = 0.0
        }

        fft(real, imaginary)
        spectrum.fill(0)
        for (bin in 0 until FFT_SIZE / 2) {
            val magnitude = sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
            val level = (magnitude * 2.0).toInt().coerceIn(0, 127)
            spectrum[bin * 2] = level.toByte()
        }

        AudioCaptureManager.publish(AudioSessionBridge.sessionId, waveform, spectrum)
    }

    private fun fft(re: DoubleArray, im: DoubleArray) {
        var j = 0
        for (i in 1 until FFT_SIZE) {
            var bit = FFT_SIZE shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val r = re[i]
                re[i] = re[j]
                re[j] = r
                val v = im[i]
                im[i] = im[j]
                im[j] = v
            }
        }

        var length = 2
        while (length <= FFT_SIZE) {
            val angle = -2.0 * PI / length
            val wLenR = cos(angle)
            val wLenI = sin(angle)
            var start = 0
            while (start < FFT_SIZE) {
                var wr = 1.0
                var wi = 0.0
                for (k in 0 until length / 2) {
                    val even = start + k
                    val odd = even + length / 2
                    val tr = re[odd] * wr - im[odd] * wi
                    val ti = re[odd] * wi + im[odd] * wr
                    re[odd] = re[even] - tr
                    im[odd] = im[even] - ti
                    re[even] += tr
                    im[even] += ti
                    val nextWr = wr * wLenR - wi * wLenI
                    wi = wr * wLenI + wi * wLenR
                    wr = nextWr
                }
                start += length
            }
            length = length shl 1
        }
    }

    override fun onFlush() {
        real.fill(0.0)
        imaginary.fill(0.0)
        samples.fill(0f)
        waveform.fill(0)
        spectrum.fill(0)
        writeIndex = 0
    }

    override fun onReset() {
        onFlush()
        sampleRate = 0
        channelCount = 0
    }

    companion object {
        private const val FFT_SIZE = 256
    }
}
