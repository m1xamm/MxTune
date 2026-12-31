package mxtune.app.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class VisualizerAudioProcessor : BaseAudioProcessor() {
    companion object {
        const val BandCount = 5
    }

    private val analyzer = PcmVisualizer(AudioLevels.buffer)

    internal var publishing: Boolean
        get() = analyzer.publishing
        set(value) { analyzer.publishing = value }

    val levels: FloatArray
        get() = analyzer.levels

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        inputAudioFormat

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        analyzer.process(
            inputBuffer,
            replaceOutputBuffer(inputBuffer.remaining()),
            inputAudioFormat.channelCount,
            inputAudioFormat.encoding,
        )
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        analyzer.configure(inputAudioFormat.sampleRate)
    }

    override fun onReset() {
        analyzer.reset()
    }
}

internal class PcmVisualizer(private val outputLevels: AudioLevelBuffer) {
    @Volatile
    var publishing = true

    private companion object {
        const val BandCount = VisualizerAudioProcessor.BandCount
        const val FftSize = 1024
        val frequencies = floatArrayOf(40f, 150f, 500f, 1500f, 4000f, 12000f)
        val gains = FloatArray(BandCount) { band ->
            val center = sqrt(frequencies[band] * frequencies[band + 1])
            val tilt = when (band) {
                0 -> 4f
                3 -> 1.5f
                4 -> 4.5f
                else -> 1f
            }
            sqrt(center / 300f).coerceIn(0.5f, 4.5f) * tilt
        }
        val window = DoubleArray(FftSize) { 0.5 * (1.0 - cos(2.0 * PI * it / (FftSize - 1))) }
        val reversed = IntArray(FftSize) { Integer.reverse(it) ushr Integer.numberOfLeadingZeros(FftSize - 1) }
        val cosine = DoubleArray(FftSize / 2) { cos(-2.0 * PI * it / FftSize) }
        val sine = DoubleArray(FftSize / 2) { sin(-2.0 * PI * it / FftSize) }
    }

    private val real = DoubleArray(FftSize)
    private val imag = DoubleArray(FftSize)
    private val smoothed = FloatArray(BandCount) { 0.12f }
    private val startBins = IntArray(BandCount)
    private val endBins = IntArray(BandCount)
    private var sampleCount = 0
    private var active = false

    @Volatile
    var levels = smoothed.copyOf()
        private set

    fun configure(sampleRate: Int) {
        val binWidth = (sampleRate.takeIf { it > 0 } ?: 44100).toFloat() / FftSize
        for (band in 0 until BandCount) {
            val start = maxOf(1, (frequencies[band] / binWidth).toInt())
            startBins[band] = start
            endBins[band] = maxOf(start, (frequencies[band + 1] / binWidth).toInt())
                .coerceAtMost(FftSize / 2 - 1)
        }
        reset()
    }

    fun reset() {
        active = false
        sampleCount = 0
        smoothed.fill(0.12f)
        levels = smoothed.copyOf()
        if (publishing) outputLevels.levels = levels
    }

    fun process(input: ByteBuffer, output: ByteBuffer, channels: Int, encoding: Int) {
        output.put(input)
        output.flip()
        if (!publishing || !outputLevels.requested) {
            if (active) reset()
            return
        }
        if (channels <= 0) return
        active = true
        var offset = 0
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frames = output.remaining() / Short.SIZE_BYTES / channels
                val scale = 1f / (32768f * channels)
                repeat(frames) {
                    var sum = 0f
                    repeat(channels) {
                        sum += output.getShort(offset)
                        offset += Short.SIZE_BYTES
                    }
                    pushSample(sum * scale)
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val frames = output.remaining() / Float.SIZE_BYTES / channels
                repeat(frames) {
                    var sum = 0f
                    repeat(channels) {
                        val sample = output.getFloat(offset)
                        if (sample.isFinite()) sum += sample
                        offset += Float.SIZE_BYTES
                    }
                    pushSample(if (sum.isFinite()) sum / channels else 0f)
                }
            }
        }
    }

    private fun pushSample(sample: Float) {
        real[reversed[sampleCount]] = sample * window[sampleCount]
        sampleCount++
        if (sampleCount == FftSize) {
            processFrame()
            sampleCount = 0
        }
    }

    private fun processFrame() {
        imag.fill(0.0)
        fft()
        val next = FloatArray(BandCount)
        for (band in 0 until BandCount) {
            val start = startBins[band]
            val end = endBins[band]
            var energy = 0.0
            for (bin in start..end) {
                energy += real[bin] * real[bin] + imag[bin] * imag[bin]
            }
            val rms = if (end >= start) sqrt(energy / (end - start + 1)) / (FftSize / 4.0) else 0.0
            val amplitude = (rms * gains[band]).toFloat()
            val decibels = 20f * log10(amplitude + 1e-5f)
            val target = ((decibels + 50f) / 34f).coerceIn(0.05f, 1f)
            val factor = if (target > smoothed[band]) 0.55f else 0.10f
            smoothed[band] += (target - smoothed[band]) * factor
            next[band] = smoothed[band].coerceIn(0.06f, 1f)
        }
        levels = next
        if (publishing) outputLevels.levels = next
    }

    private fun fft() {
        var length = 2
        while (length <= FftSize) {
            val half = length / 2
            val stride = FftSize / length
            var start = 0
            while (start < FftSize) {
                for (k in 0 until half) {
                    val angle = k * stride
                    val a = start + k
                    val b = a + half
                    val vReal = real[b] * cosine[angle] - imag[b] * sine[angle]
                    val vImag = real[b] * sine[angle] + imag[b] * cosine[angle]
                    real[b] = real[a] - vReal
                    imag[b] = imag[a] - vImag
                    real[a] += vReal
                    imag[a] += vImag
                }
                start += length
            }
            length = length shl 1
        }
    }
}
