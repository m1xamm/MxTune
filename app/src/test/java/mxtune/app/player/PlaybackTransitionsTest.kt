package mxtune.app.player

import androidx.media3.common.C
import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTransitionsTest {
    @Test
    fun transitionUsesRealTimeAndLeavesHalfOfEachTrackUnmixed() {
        assertEquals(5000L, overlapDurationMs(5, 180000L, 1f, 240000L))
        assertEquals(3000L, overlapDurationMs(12, 12000L, 2f, 30000L))
        assertEquals(2000L, overlapDurationMs(12, 12000L, 0.5f, 4000L))
        assertEquals(12000L, overlapDurationMs(12, 12000L, 0.5f, 30000L))
    }

    @Test
    fun unknownDurationsAndInvalidSpeedDoNotStartTransitions() {
        assertEquals(0L, overlapDurationMs(5, C.TIME_UNSET, 1f, 10000L))
        assertEquals(0L, overlapDurationMs(5, 10000L, 1f, C.TIME_UNSET))
        assertEquals(0L, overlapDurationMs(5, 10000L, 0f, 10000L))
    }

    @Test
    fun gainsHaveConstantCombinedPowerAndStayWithinBounds() {
        assertEquals(0f, fadeGain(-0.1f), 0f)
        assertEquals(1f, fadeGain(1.1f), 0f)
        var last = 0f
        for (i in 0..100) {
            val arriving = fadeGain(i / 100f)
            val leaving = fadeGain(1f - i / 100f)
            assertTrue(arriving >= last)
            assertEquals(1f, arriving * arriving + leaving * leaving, 0.00001f)
            last = arriving
        }
    }

    @Test
    fun preloadingAndReleasingOtherTrackDoNotReplaceCurrentVisualizerLevels() {
        val levels = AudioLevelBuffer { 0L }
        val initial = levels.levels
        val visualizer = PcmVisualizer(levels)
        visualizer.publishing = false
        visualizer.configure(44100)
        val input = ByteArray(2048) { it.toByte() }
        val output = ByteBuffer.allocate(input.size)
        visualizer.process(ByteBuffer.wrap(input), output, 1, C.ENCODING_PCM_16BIT)
        assertArrayEquals(input, output.array())
        assertSame(initial, levels.levels)
        visualizer.publishing = true
        output.clear()
        visualizer.process(ByteBuffer.wrap(input), output, 1, C.ENCODING_PCM_16BIT)
        val active = levels.levels
        assertNotSame(initial, active)
        visualizer.publishing = false
        visualizer.reset()
        assertSame(active, levels.levels)
    }
}
