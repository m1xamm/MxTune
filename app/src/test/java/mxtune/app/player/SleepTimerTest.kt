package mxtune.app.player

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    @Test
    fun finishTrackIncludesTheLastRepeatOnlyOnce() {
        assertEquals(0L, repeatedTrackEndMs(0, 21_000))
        assertEquals(30_000L, repeatedTrackEndMs(30_000, 30_000))
        assertEquals(60_000L, repeatedTrackEndMs(30_000, 30_001))
    }

    @Test
    fun clockChoosesTheNextOccurrenceAcrossMidnight() {
        val now = ZonedDateTime.parse("2026-12-31T23:50:15Z")
        val clock = SleepSettings(mode = SleepMode.Clock, hour = 0, minute = 10)
        assertEquals(1_185_000L, clock.durationMs(now))
        assertEquals(585_000L, clock.copy(hour = 23, minute = 0).durationMs(now.minusHours(1)))
        assertEquals(86_400_000L, clock.durationMs(now.plusMinutes(20).withSecond(0)))
        assertEquals(900_000L, SleepSettings(minutes = 15).durationMs(now))
    }

    @Test
    fun clockUsesTheLocalTimeOnDaysWithChangingUtcOffsets() {
        val now = ZonedDateTime.parse("2026-03-28T23:00:00+01:00[Europe/Berlin]")
        val clock = SleepSettings(mode = SleepMode.Clock, hour = 4, minute = 0)
        assertEquals(4 * 3_600_000L, clock.durationMs(now))
    }

    @Test
    fun pausedCountdownExcludesPausedIntervalAndCanBeExtended() {
        val timer = SleepCountdown(60_000L, 0)
        assertEquals(60_000L, timer.update(0, true))
        assertEquals(58_500L, timer.update(1_500, false))
        assertEquals(58_500L, timer.update(120_000, true))
        timer.extend(5)
        assertEquals(358_000L, timer.update(120_500, true))
        assertEquals(0L, timer.update(600_000, true))
    }

    @Test
    fun gainIsSmoothAndNeverBoostsVolume() {
        assertEquals(1f, sleepGain(0, 0), 0f)
        assertEquals(1f, sleepGain(3_601_000, 3_600_000), 0f)
        assertEquals(0.7071f, sleepGain(1_800_000, 3_600_000), 0.0001f)
        assertEquals(0f, sleepGain(0, 10_000), 0f)
    }

    @Test
    fun shakeRequiresTwoDistinctPeaksAndHasACooldown() {
        val detector = ShakeDetector()
        assertFalse(detector.detect(0, 600f, 2))
        assertFalse(detector.detect(100, 600f, 2))
        assertFalse(detector.detect(120, 100f, 2))
        assertTrue(detector.detect(150, 600f, 2))
        assertFalse(detector.detect(200, 100f, 2))
        assertFalse(detector.detect(280, 600f, 2))
        assertFalse(detector.detect(400, 100f, 2))
        assertFalse(detector.detect(500, 600f, 2))
        assertFalse(detector.detect(3500, 600f, 1))
        assertFalse(detector.detect(3600, 100f, 1))
        assertFalse(detector.detect(3700, 900f, 1))
        assertFalse(detector.detect(3800, 100f, 1))
        assertTrue(detector.detect(3900, 900f, 1))
    }
}
