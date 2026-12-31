package mxtune.app.player

import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerTest {
    @Test fun simpleLevelsSpanFullRangeAndKeepFineAdjustmentsUntilMoved() {
        for (range in toneRanges) {
            val flat = EqualizerCurve()
            for (level in -6..6) {
                val adjusted = flat.adjustTone(range, level)
                assertEquals(level, adjusted.toneLevel(range))
                assertTrue(range.all { adjusted.steps[it] == level * 4 })
                assertTrue(adjusted.steps.indices.filterNot { it in range }.all { adjusted.steps[it] == 0 })
            }
            val fine = flat.adjust(range.first..range.first, -3)
            assertEquals(fine, fine.adjustTone(range, fine.toneLevel(range)))
            val raised = fine.adjustTone(range, 2)
            assertEquals(3, raised.steps[range.last] - raised.steps[range.first])
        }
    }

    @Test fun broadChangesKeepFineOffsetsAndOtherBands() {
        val original = EqualizerCurve(listOf(0, 3, -3, 1, -4, 7, 0, 0, 0, 0))
        val bass = original.adjust(toneRanges.first(), 5)
        assertEquals(listOf(5, 8, 2), bass.steps.take(3))
        assertEquals(original, bass.adjust(toneRanges.first(), 0))
        assertEquals(24, bass.adjust(toneRanges.first(), 24).level(toneRanges.first()))
    }

    @Test fun neutralAndBypassPreservePcmExactly() {
        val filter = PcmEqualizer(44100, 2)
        val raw = ByteArray(8192) { it.toByte() }
        for (curve in listOf(null, EqualizerCurve())) {
            val output = ByteBuffer.allocate(raw.size)
            filter.process(ByteBuffer.wrap(raw), output, false, curve)
            assertTrue(raw.contentEquals(output.array()))
        }
    }

    @Test fun everyBandReachesItsRelativeGainWithoutStereoLeakage() {
        for (rate in listOf(44100, 48000)) {
            val curve = EqualizerCurve(listOf(-5, 8, 0, 6, 2, -6, 4, 0, -4, 9))
            val measured = bandFrequencies.map { hz ->
                val samples = ByteBuffer.allocate(rate * 8)
                repeat(rate) {
                    samples.putFloat((0.1 * sin(2 * PI * hz * it / rate)).toFloat()).putFloat(0f)
                }
                samples.flip()
                val out = ByteBuffer.allocate(samples.capacity())
                PcmEqualizer(rate, 2).process(samples, out, true, curve)
                var energy = 0.0
                for (i in rate / 2 until rate) {
                    val value = out.getFloat(i * 8)
                    energy += value * value
                    assertEquals(0f, out.getFloat(i * 8 + 4), 0f)
                }
                10 * log10(energy / (rate * 0.0025))
            }
            for (i in measured.indices) {
                assertEquals(curve.steps[i] / 2.0, measured[i] - measured[2], 0.15)
            }
        }
    }

    @Test fun extremeChangesRemainBoundedAndReturnToBypass() {
        val filter = PcmEqualizer(22050, 1)
        val signal = ByteBuffer.allocate(4096)
        repeat(1024) { signal.putFloat(if (it % 9 == 0) -1f else 1f) }
        val output = ByteBuffer.allocate(signal.capacity())
        repeat(12) { round ->
            val curve = EqualizerCurve(List(10) { if ((it + round) % 2 == 0) 24 else -24 })
            signal.rewind()
            output.clear()
            filter.process(signal, output, true, curve)
            repeat(1024) { assertTrue(abs(output.getFloat(it * 4)) <= 1f) }
        }
        signal.rewind()
        output.clear()
        filter.process(signal, output, true, null)
        assertEquals(signal.getFloat(4092), output.getFloat(4092), 0f)
    }
}
