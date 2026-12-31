package mxtune.app.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal class EqualizerProcessor(private val preferences: SoundPreferences) : BaseAudioProcessor() {
    private var filter: PcmEqualizer? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        filter = PcmEqualizer(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
    }

    override fun onReset() {
        filter = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining())
        checkNotNull(filter).process(
            inputBuffer, output, inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT,
            preferences.activeCurve,
        )
        output.flip()
    }
}

internal class PcmEqualizer(sampleRate: Int, private val channels: Int) {
    private val frequencies = bandFrequencies.takeWhile { it * 2 < sampleRate }
    private val bands = Array(frequencies.size) { Band(2 * PI * frequencies[it] / sampleRate, channels) }
    private val rampFrames = (sampleRate / 50).coerceAtLeast(1)
    private var remaining = 0
    private var previous: EqualizerCurve? = null
    private var initialized = false
    private var trim = 1.0
    private var trimStep = 0.0

    private fun tune(curve: EqualizerCurve?) {
        for (i in bands.indices) bands[i].setGain((curve?.steps?.get(i) ?: 0) * 0.5)
        repeat(4) {
            for (i in bands.indices) {
                var target = (curve?.steps?.get(i) ?: 0) * 0.5
                for (j in bands.indices) {
                    if (j != i) target -= bands[j].response(bands[i].omega)
                }
                bands[i].setGain(target.coerceIn(-30.0, 30.0))
            }
        }
        var peak = 1.0
        for (band in bands) {
            for (offset in -3..3) {
                val omega = band.omega * 2.0.pow(offset / 8.0)
                if (omega >= PI) continue
                var power = 1.0
                for (filter in bands) power *= filter.power(omega)
                peak = maxOf(peak, power)
            }
        }
        val targetTrim = 1.0 / sqrt(peak)
        remaining = if (initialized) rampFrames else 0
        if (remaining == 0) trim = targetTrim
        trimStep = (targetTrim - trim) / remaining.coerceAtLeast(1)
        for (band in bands) band.transition(remaining)
        previous = curve
    }

    fun process(input: ByteBuffer, output: ByteBuffer, floatPcm: Boolean, curve: EqualizerCurve?) {
        val active = curve?.takeIf { it.steps.any { gain -> gain != 0 } }
        if (previous != active) tune(active)
        initialized = true
        if (active == null && remaining == 0) {
            output.put(input)
            return
        }
        val frameBytes = channels * if (floatPcm) 4 else 2
        while (input.remaining() >= frameBytes) {
            if (remaining > 0) {
                remaining--
                trim += trimStep
                for (band in bands) band.advance()
                if (remaining == 0 && active == null) {
                    for (band in bands) band.reset()
                    trim = 1.0
                    output.put(input)
                    return
                }
            }
            for (channel in 0 until channels) {
                var sample = if (floatPcm) input.float.toDouble() else input.short / 32768.0
                if (!sample.isFinite()) sample = 0.0
                for (band in bands) sample = band.apply(sample, channel)
                sample *= trim
                if (abs(sample) > 0.96) {
                    val excess = abs(sample) - 0.96
                    sample = Math.copySign(0.96 + 0.04 * excess / (0.04 + excess), sample)
                }
                if (floatPcm) output.putFloat(sample.toFloat())
                else output.putShort((sample * 32768).roundToInt().coerceIn(-32768, 32767).toShort())
            }
        }
        output.put(input)
    }

    private class Band(val omega: Double, channels: Int) {
        private val cosine = cos(omega)
        private val alpha = sin(omega) / 3.2
        private val history = DoubleArray(4 * channels)
        private var amplitude = 1.0
        private var feedback = 1.0 / (1 + alpha)
        private var mix = 0.0
        private var feedbackStep = 0.0
        private var mixStep = 0.0

        fun setGain(db: Double) {
            amplitude = 10.0.pow(db / 40)
        }

        fun power(angle: Double): Double {
            val x = cos(angle) - cosine
            val y = alpha * sin(angle)
            val a = y * amplitude
            val b = y / amplitude
            return (x * x + a * a) / (x * x + b * b)
        }

        fun response(angle: Double) = 10 * log10(power(angle))

        fun transition(frames: Int) {
            val target = 1.0 / (1 + alpha / amplitude)
            val gain = alpha * (amplitude - 1 / amplitude) * target
            if (frames == 0) {
                feedback = target
                mix = gain
            }
            feedbackStep = (target - feedback) / frames.coerceAtLeast(1)
            mixStep = (gain - mix) / frames.coerceAtLeast(1)
        }

        fun advance() {
            feedback += feedbackStep
            mix += mixStep
        }

        fun reset() {
            history.fill(0.0)
        }

        fun apply(input: Double, channel: Int): Double {
            val i = channel * 4
            val difference = mix * (input - history[i + 1]) +
                2 * feedback * (cosine * history[i + 2] - history[i + 3]) + history[i + 3]
            history[i + 1] = history[i]
            history[i] = input
            history[i + 3] = history[i + 2]
            history[i + 2] = difference
            return input + difference
        }
    }
}
