package mxtune.app.player

import androidx.media3.common.C
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualizerAudioProcessorTest {
    private var nowNs = 0L
    private val buffer = AudioLevelBuffer { nowNs }
    private val visualizer = PcmVisualizer(buffer).apply { configure(32768) }

    @Test
    fun demandStartsOnReadAndExpiresAcrossClockWrap() {
        assertFalse(buffer.requested)
        nowNs = Long.MAX_VALUE - 20_000_000L
        assertSame(visualizer.levels, buffer.levels)
        nowNs += 249_999_999L
        assertTrue(buffer.requested)
        buffer.levels = visualizer.levels
        nowNs++
        assertFalse(buffer.requested)
        assertSame(visualizer.levels, buffer.levels)
        nowNs += 100_000_000L
        assertSame(visualizer.levels, buffer.levels)
        nowNs += 150_000_000L
        assertTrue(buffer.requested)
    }

    @Test
    fun idlePlaybackPassesThroughAndDiscardsPartialAnalysis() {
        val initial = visualizer.levels
        process(ByteArray(4096))
        assertSame(initial, visualizer.levels)
        assertSame(initial, buffer.levels)
        process(ByteArray(1024))
        nowNs += 250_000_000L
        process(ByteArray(1024))
        val afterIdle = buffer.levels
        process(ByteArray(1024))
        assertSame(afterIdle, visualizer.levels)
        process(ByteArray(1024))
        assertNotSame(afterIdle, visualizer.levels)
    }

    @Test
    fun stereoPcmAcrossBuffersProducesExpectedBandWithoutMutatingSnapshots() {
        val initial = buffer.levels
        val data = ByteBuffer.allocate(4096).order(ByteOrder.nativeOrder())
        repeat(1024) { frame ->
            val sample = (sin(2 * PI * frame / 32) * 16000).toInt().toShort()
            data.putShort(sample).putShort(sample)
        }
        process(data.array().copyOfRange(0, 512), channels = 2)
        assertSame(initial, visualizer.levels)
        process(data.array().copyOfRange(512, 4096), channels = 2)
        val measured = buffer.levels
        assertArrayEquals(floatArrayOf(0.113f, 0.113f, 0.604f, 0.113f, 0.113f), measured, 0.001f)
        visualizer.reset()
        assertArrayEquals(initial, buffer.levels, 0f)
        assertEquals(0.604f, measured[2], 0.001f)
    }

    @Test
    fun invalidFloatSamplesCannotPoisonLevelsOrChangeOutputBytes() {
        val initial = buffer.levels
        val data = ByteBuffer.allocate(4096).order(ByteOrder.nativeOrder())
        data.putFloat(Float.NaN).putFloat(Float.POSITIVE_INFINITY).putFloat(Float.NEGATIVE_INFINITY)
        process(data.array(), encoding = C.ENCODING_PCM_FLOAT)
        assertNotSame(initial, visualizer.levels)
        assertArrayEquals(FloatArray(5) { 0.113f }, visualizer.levels, 0.0001f)
        process(ByteArray(4096), encoding = C.ENCODING_PCM_FLOAT)
        assertTrue(visualizer.levels.all { it.isFinite() })
    }

    @Test
    fun unsupportedBandsStayFiniteForLowAndMalformedSampleRates() {
        for (rate in listOf(-1, 0, 1, 2000, 4000, 8000, 44100, 192000)) {
            visualizer.configure(rate)
            val initial = buffer.levels
            process(ByteArray(2048))
            assertNotSame(initial, visualizer.levels)
            assertTrue(visualizer.levels.all { it in 0.06f..1f })
        }
    }

    @Test
    fun partialFramesAndUnknownFormatsAreForwarded() {
        val initial = buffer.levels
        process(byteArrayOf(1, 2, 3), channels = 2)
        process(ByteArray(4096), channels = 0)
        process(ByteArray(4096), encoding = C.ENCODING_INVALID)
        assertSame(initial, visualizer.levels)
    }

    private fun process(bytes: ByteArray, channels: Int = 1, encoding: Int = C.ENCODING_PCM_16BIT) {
        val input = ByteBuffer.allocateDirect(bytes.size + 8).order(ByteOrder.nativeOrder())
        input.position(4)
        input.put(bytes).flip()
        input.position(4)
        val output = ByteBuffer.allocateDirect(bytes.size + 4).order(ByteOrder.nativeOrder())
        visualizer.process(input, output, channels, encoding)
        assertFalse(input.hasRemaining())
        assertEquals(0, output.position())
        assertEquals(bytes.size, output.remaining())
        val actual = ByteArray(output.remaining())
        output.get(actual)
        assertArrayEquals(bytes, actual)
    }
}
