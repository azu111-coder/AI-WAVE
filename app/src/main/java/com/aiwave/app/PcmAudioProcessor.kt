package com.aiwave.app

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * PCM observer based on the Media3 AudioProcessor pattern used by Starman Sound.
 *
 * The processor always emits ordinary stereo PCM16 to the sink. Analysis is
 * best-effort and can never block or replace the audio stream with generated data.
 * It reads only ExoPlayer's decoded output; it never opens the microphone.
 */
@androidx.media3.common.util.UnstableApi
class PcmAudioProcessor : BaseAudioProcessor() {

    private var inputChannels = 2
    private var inputEncoding = C.ENCODING_PCM_16BIT
    private val real = DoubleArray(FFT_SIZE)
    private val imaginary = DoubleArray(FFT_SIZE)
    private val waveform = ByteArray(FFT_SIZE)
    private val fftFrame = FloatArray(FFT_SIZE)
    private var sampleWriteIndex = 0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.channelCount !in 1..2 ||
            (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
             inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT)
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }

        inputChannels = inputAudioFormat.channelCount
        inputEncoding = inputAudioFormat.encoding

        // Normalize to the stable PCM16 stereo format consumed by AudioTrack.
        return AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = if (inputEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val bytesPerFrame = bytesPerSample * inputChannels
        val frameCount = inputBuffer.remaining() / bytesPerFrame
        if (frameCount <= 0) return

        val input = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val start = input.position()
        val output = replaceOutputBuffer(frameCount * 4).order(ByteOrder.LITTLE_ENDIAN)

        // Tap every decoded sample into a rolling FFT window. This also works when
        // Media3 splits PCM into chunks smaller than the FFT size.
        try {
            for (frame in 0 until frameCount) {
                val mono = readMonoSample(input, start + frame * bytesPerFrame, bytesPerSample)
                fftFrame[sampleWriteIndex] = mono
                waveform[sampleWriteIndex] = (mono * 127f).toInt().coerceIn(-127, 127).toByte()
                sampleWriteIndex++
                if (sampleWriteIndex == FFT_SIZE) {
                    sampleWriteIndex = 0
                    publishSpectrum()
                }
            }
        } catch (_: Exception) {
            // A visualizer error must never interrupt the audio path.
        }

        // Copy/convert every frame to stereo PCM16. Mono sources are duplicated.
        for (frame in 0 until frameCount) {
            val offset = start + frame * bytesPerFrame
            val left: Float
            val right: Float
            if (inputChannels == 1) {
                val mono = readSample(input, offset, inputEncoding)
                left = mono
                right = mono
            } else {
                left = readSample(input, offset, inputEncoding)
                right = readSample(input, offset + bytesPerSample, inputEncoding)
            }
            output.putShort(toPcm16(left))
            output.putShort(toPcm16(right))
        }

        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    private fun readMonoSample(buffer: ByteBuffer, offset: Int, bytesPerSample: Int): Float {
        return if (inputChannels == 1) {
            readSample(buffer, offset, inputEncoding)
        } else {
            (readSample(buffer, offset, inputEncoding) +
             readSample(buffer, offset + bytesPerSample, inputEncoding)) * 0.5f
        }
    }

    private fun readSample(buffer: ByteBuffer, offset: Int, encoding: Int): Float {
        return if (encoding == C.ENCODING_PCM_FLOAT) {
            buffer.getFloat(offset).coerceIn(-1f, 1f)
        } else {
            buffer.getShort(offset).toFloat() / 32768f
        }
    }

    private fun toPcm16(value: Float): Short =
        (value.coerceIn(-1f, 1f) * 32767f).toInt().toShort()

    private fun publishSpectrum() {
        for (i in 0 until FFT_SIZE) {
            val window = 0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))
            real[i] = fftFrame[i].toDouble() * window
            imaginary[i] = 0.0
        }

        fft(real, imaginary)
        val spectrum = ByteArray(FFT_SIZE)
        for (bin in 0 until FFT_SIZE / 2) {
            val magnitude = sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin])
            spectrum[bin * 2] = (magnitude * 2.0).toInt().coerceIn(0, 127).toByte()
            spectrum[bin * 2 + 1] = 0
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
                val r = re[i]; re[i] = re[j]; re[j] = r
                val v = im[i]; im[i] = im[j]; im[j] = v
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
        fftFrame.fill(0f)
        waveform.fill(0)
        sampleWriteIndex = 0
    }

    override fun onReset() = onFlush()

    companion object {
        private const val FFT_SIZE = 256
    }
}
