package com.aiwave.app

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Media3 output tap, following the BaseAudioProcessor pattern used by Starman Sound
 * and MeetMusic. PCM is analysed inside ExoPlayer's decoded audio path and forwarded
 * unchanged in timing; no microphone, AudioRecord, or Android Visualizer API is used.
 *
 * The sink receives stereo PCM16. Mono and float decoder output are converted safely.
 * Analysis is best-effort and is never allowed to interrupt the playback path.
 */
@androidx.media3.common.util.UnstableApi
class PcmAudioProcessor : BaseAudioProcessor() {

    private var inputChannels = 2
    private var inputEncoding = C.ENCODING_PCM_16BIT

    private val sampleRing = FloatArray(FFT_SIZE)
    private var writeIndex = 0
    private var samplesSeen = 0
    private var samplesSinceFrame = 0

    // FFT is deliberately kept off Media3's audio thread. The audio thread only
    // copies the newest 1024-sample window into this single-slot mailbox.
    private val analysisLock = Object()
    private val pendingSamples = FloatArray(FFT_SIZE)
    private val workerSamples = FloatArray(FFT_SIZE)
    @Volatile private var workerStopped = false
    private var analysisPending = false
    private val analysisWorker = Thread({
        while (!workerStopped) {
            try {
                synchronized(analysisLock) {
                    while (!analysisPending && !workerStopped) analysisLock.wait()
                    if (workerStopped) return@Thread
                    pendingSamples.copyInto(workerSamples)
                    analysisPending = false
                }
                publishAnalysis(workerSamples)
            } catch (_: InterruptedException) {
                if (workerStopped) return@Thread
            } catch (_: Exception) {
                // Visual analysis must never affect playback.
            }
        }
    }, "iWay-FFT-Analysis").apply {
        isDaemon = true
        priority = Thread.NORM_PRIORITY - 1
        start()
    }

    private val real = DoubleArray(FFT_SIZE)
    private val imaginary = DoubleArray(FFT_SIZE)
    private val window = DoubleArray(FFT_SIZE)
    private val windowSum: Double

    init {
        var sum = 0.0
        for (i in 0 until FFT_SIZE) {
            window[i] = 0.5 - 0.5 * cos(2.0 * PI * i / (FFT_SIZE - 1))
            sum += window[i]
        }
        windowSum = sum
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.channelCount !in 1..2 ||
            (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
             inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT)
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }

        inputChannels = inputAudioFormat.channelCount
        inputEncoding = inputAudioFormat.encoding

        // Keep the output format predictable for AudioTrack on all supported devices.
        return AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = if (inputEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val bytesPerInputFrame = bytesPerSample * inputChannels
        val frameCount = inputBuffer.remaining() / bytesPerInputFrame
        if (frameCount <= 0) return

        val input = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val start = input.position()
        val output = replaceOutputBuffer(frameCount * 4).order(ByteOrder.LITTLE_ENDIAN)

        // Tap decoded PCM into a rolling window. FFT runs at a fixed hop interval,
        // independent of how Media3 divides decoder buffers.
        for (frame in 0 until frameCount) {
            val offset = start + frame * bytesPerInputFrame
            val mono = if (inputChannels == 1) {
                readSample(input, offset)
            } else {
                (readSample(input, offset) +
                 readSample(input, offset + bytesPerSample)) * 0.5f
            }

            sampleRing[writeIndex] = mono
            writeIndex = (writeIndex + 1) % FFT_SIZE
            samplesSeen++
            samplesSinceFrame++

            if (samplesSeen >= FFT_SIZE && samplesSinceFrame >= HOP_SIZE) {
                samplesSinceFrame = 0
                enqueueLatestAnalysisFrame()
            }
        }

        // Forward every decoded frame as stereo PCM16; mono is duplicated.
        for (frame in 0 until frameCount) {
            val offset = start + frame * bytesPerInputFrame
            val left: Float
            val right: Float
            if (inputChannels == 1) {
                val mono = readSample(input, offset)
                left = mono
                right = mono
            } else {
                left = readSample(input, offset)
                right = readSample(input, offset + bytesPerSample)
            }
            output.putShort(toPcm16(left))
            output.putShort(toPcm16(right))
        }

        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }

    private fun readSample(buffer: ByteBuffer, offset: Int): Float =
        if (inputEncoding == C.ENCODING_PCM_FLOAT) {
            buffer.getFloat(offset).coerceIn(-1f, 1f)
        } else {
            buffer.getShort(offset).toFloat() / 32768f
        }

    private fun toPcm16(value: Float): Short =
        (value.coerceIn(-1f, 1f) * 32767f).toInt().toShort()

    private fun enqueueLatestAnalysisFrame() {
        // Never wait for FFT. If analysis is behind, replace the pending frame
        // instead of building a queue of stale frames and visible latency.
        synchronized(analysisLock) {
            for (i in 0 until FFT_SIZE) {
                pendingSamples[i] = sampleRing[(writeIndex + i) % FFT_SIZE]
            }
            analysisPending = true
            analysisLock.notify()
        }
    }

    private fun publishAnalysis(samples: FloatArray) {
        // This method runs only on iWay-FFT-Analysis, never on Media3's audio thread.
        for (i in 0 until FFT_SIZE) {
            real[i] = samples[i].toDouble() * window[i]
            imaginary[i] = 0.0
        }
        fft(real, imaginary)

        // Compress the full FFT into 64 logarithmic frequency bands. The UI consumes
        // real/imaginary byte pairs, so each band is encoded in the real component.
        val spectrum = ByteArray(BAND_COUNT * 2)
        for (band in 0 until BAND_COUNT) {
            val startBin = maxOf(1, floor(2.0.pow(band.toDouble() / BAND_COUNT * 9.0)).toInt())
            val endBin = maxOf(startBin + 1, floor(2.0.pow((band + 1.0) / BAND_COUNT * 9.0)).toInt())
                .coerceAtMost(FFT_SIZE / 2)
            var magnitudeSum = 0.0
            var count = 0
            for (bin in startBin until endBin) {
                val magnitude = sqrt(real[bin] * real[bin] + imaginary[bin] * imaginary[bin]) *
                    2.0 / windowSum
                magnitudeSum += magnitude
                count++
            }
            val magnitude = if (count > 0) magnitudeSum / count else 0.0
            val db = 20.0 * log10(magnitude.coerceAtLeast(1e-6))
            val normalized = ((db + 60.0) / 60.0).coerceIn(0.0, 1.0)
            spectrum[band * 2] = (normalized * 88.0).toInt().toByte()
            spectrum[band * 2 + 1] = 0
        }

        // A 256-sample waveform window is enough for the circular waveform scene.
        val wave = ByteArray(WAVEFORM_SIZE)
        val waveStart = FFT_SIZE - WAVEFORM_SIZE
        for (i in 0 until WAVEFORM_SIZE) {
            wave[i] = (samples[waveStart + i] * 127f)
                .toInt().coerceIn(-127, 127).toByte()
        }

        AudioCaptureManager.publish(AudioSessionBridge.sessionId, wave, spectrum)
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
        sampleRing.fill(0f)
// FFT scratch arrays are owned by the worker; do not mutate them here.
        writeIndex = 0
        samplesSeen = 0
        samplesSinceFrame = 0
        synchronized(analysisLock) { analysisPending = false }
    }

    override fun onReset() = onFlush()

    companion object {
        private const val FFT_SIZE = 1024
        private const val HOP_SIZE = 512
        private const val BAND_COUNT = 64
        private const val WAVEFORM_SIZE = 256
    }
}
