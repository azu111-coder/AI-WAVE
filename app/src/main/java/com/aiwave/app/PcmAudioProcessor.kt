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
 * Media3 output tap. Decoded PCM is analysed inside ExoPlayer's audio path.
 * No microphone, AudioRecord, or Android Visualizer API is used.
 *
 * The sink receives stereo PCM16. Mono and float decoder output are converted safely.
 * Analysis is best-effort and must never interrupt playback.
 */
object AudioPipelineDiagnostics {
    @Volatile var sampleRate: Int = 0
    @Volatile var inputChannels: Int = 0
    @Volatile var inputEncoding: Int = 0
    @Volatile var processedFrames: Long = 0L
    fun summary(): String {
        val format = when (inputEncoding) { C.ENCODING_PCM_FLOAT -> "PCM float"; C.ENCODING_PCM_16BIT -> "PCM 16-bit"; else -> "ожидание PCM" }
        val channels = when (inputChannels) { 1 -> "mono"; 2 -> "stereo"; else -> "каналы=" + inputChannels }
        val rate = if (sampleRate > 0) (sampleRate / 1000f).toString() + " kHz" else "частота неизвестна"
        return "PCM: " + channels + " · " + format + " · " + rate + " · кадров: " + processedFrames
    }
}
/**
 * Optional stereo-width effect for ordinary two-channel music. Native Android
 * Spatializer is reserved for multichannel streams and is never duplicated here.
 */
object AudioSpatialDsp {
    @Volatile
    var widthFactor: Float = 1f
        private set

    fun setMode(mode: String) {
        widthFactor = when (mode) {
            "NATURAL" -> 1.08f
            "WIDE", "STEREO_WIDE" -> 1.20f
            "SURROUND" -> 1.35f
            else -> 1f
        }
    }
}

@androidx.media3.common.util.UnstableApi
class PcmAudioProcessor : BaseAudioProcessor() {

    private var inputChannels = 2
    private var inputEncoding = C.ENCODING_PCM_16BIT

    private val sampleRing = FloatArray(FFT_SIZE)
    private var writeIndex = 0
    private var samplesSeen = 0
    private var samplesSinceFrame = 0

    // Single-slot mailbox: audio thread replaces stale frames instead of queuing latency.
    private val analysisLock = Object()
    private val pendingSamples = FloatArray(FFT_SIZE)
    private val workerSamples = FloatArray(FFT_SIZE)
    @Volatile private var workerStopped = true
    private var analysisPending = false
    private var analysisWorker: Thread? = null

    // Scratch arrays are exclusively owned by the analysis worker.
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
        if (inputAudioFormat.channelCount !in 1..32 ||
            (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
             inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT)
        ) {
            throw UnhandledAudioFormatException(inputAudioFormat)
        }

        inputChannels = inputAudioFormat.channelCount
        inputEncoding = inputAudioFormat.encoding
        AudioPipelineDiagnostics.sampleRate = inputAudioFormat.sampleRate
        AudioPipelineDiagnostics.inputChannels = inputAudioFormat.channelCount
        AudioPipelineDiagnostics.inputEncoding = inputAudioFormat.encoding

        // Preserve multichannel PCM bit-for-bit so Android's native Spatializer can
        // receive 5.1/7.1 audio. The visual analyzer taps front L/R without downmixing.
        if (inputAudioFormat.channelCount > 2) {
            stopAnalysisWorker()
            return inputAudioFormat
        }

        startAnalysisWorker()
        return AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    private fun startAnalysisWorker() {
        synchronized(analysisLock) {
            if (analysisWorker?.isAlive == true) return
            workerStopped = false
            analysisWorker = Thread({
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
        }
    }

    private fun stopAnalysisWorker() {
        val worker = synchronized(analysisLock) {
            workerStopped = true
            analysisPending = false
            analysisLock.notifyAll()
            analysisWorker
        }
        worker?.interrupt()
        if (worker != null && worker !== Thread.currentThread()) {
            // FFT and listener delivery are bounded; reset is a lifecycle operation,
            // not part of the per-buffer playback hot path. Finish shutdown even if
            // the caller was interrupted, then restore its interrupt status.
            var interrupted = false
            while (worker.isAlive) {
                try {
                    worker.join()
                } catch (_: InterruptedException) {
                    interrupted = true
                    worker.interrupt()
                }
            }
            if (interrupted) Thread.currentThread().interrupt()
        }
        synchronized(analysisLock) {
            if (analysisWorker === worker && worker?.isAlive != true) {
                analysisWorker = null
            }
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = if (inputEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val bytesPerInputFrame = bytesPerSample * inputChannels
        val frameCount = inputBuffer.remaining() / bytesPerInputFrame
        if (frameCount <= 0) return
        AudioPipelineDiagnostics.processedFrames += frameCount

        if (inputChannels > 2) {
            val input = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val start = input.position()
            val output = replaceOutputBuffer(inputBuffer.remaining())
            output.put(inputBuffer)
            output.flip()

            // Analyze the front-left/front-right pair while passing every channel
            // through unchanged to Android's multichannel spatialization pipeline.
            val analysisInput = input
            for (frame in 0 until frameCount) {
                val offset = start + frame * bytesPerInputFrame
                val left = readSample(analysisInput, offset)
                val right = readSample(analysisInput, offset + bytesPerSample)
                val mono = (left + right) * 0.5f
                sampleRing[writeIndex] = mono
                writeIndex = (writeIndex + 1) % FFT_SIZE
                samplesSeen++
                samplesSinceFrame++
                if (samplesSeen >= FFT_SIZE && samplesSinceFrame >= HOP_SIZE) {
                    samplesSinceFrame = 0
                    enqueueLatestAnalysisFrame()
                }
            }
            return
        }

        val spatialWidth = AudioSpatialDsp.widthFactor
        val input = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val start = input.position()
        val output = replaceOutputBuffer(frameCount * 4).order(ByteOrder.LITTLE_ENDIAN)

        // One pass only: read each decoded sample once, write PCM16 output, and tap mono
        // samples into the FFT ring. This keeps avoidable work off Media3's audio thread.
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

            if (inputChannels == 2 && spatialWidth != 1f) {
                val mid = (left + right) * 0.5f
                val side = (left - right) * 0.5f * spatialWidth
                output.putShort(toPcm16(mid + side))
                output.putShort(toPcm16(mid - side))
            } else {
                output.putShort(toPcm16(left))
                output.putShort(toPcm16(right))
            }

            val mono = if (inputChannels == 1) left else (left + right) * 0.5f
            sampleRing[writeIndex] = mono
            writeIndex = (writeIndex + 1) % FFT_SIZE
            samplesSeen++
            samplesSinceFrame++

            if (samplesSeen >= FFT_SIZE && samplesSinceFrame >= HOP_SIZE) {
                samplesSinceFrame = 0
                enqueueLatestAnalysisFrame()
            }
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
        synchronized(analysisLock) {
            if (workerStopped) return
            for (i in 0 until FFT_SIZE) {
                pendingSamples[i] = sampleRing[(writeIndex + i) % FFT_SIZE]
            }
            analysisPending = true
            analysisLock.notify()
        }
    }

    private fun publishAnalysis(samples: FloatArray) {
        for (i in 0 until FFT_SIZE) {
            real[i] = samples[i].toDouble() * window[i]
            imaginary[i] = 0.0
        }
        fft(real, imaginary)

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
                    val odd = start + k + length / 2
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
        writeIndex = 0
        samplesSeen = 0
        samplesSinceFrame = 0
        synchronized(analysisLock) { analysisPending = false }
    }

    override fun onReset() {
        stopAnalysisWorker()
        onFlush()
    }

    companion object {
        private const val FFT_SIZE = 1024
        private const val HOP_SIZE = 512
        private const val BAND_COUNT = 64
        private const val WAVEFORM_SIZE = 256
    }
}
