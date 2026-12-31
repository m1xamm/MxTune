package mxtune.app.history

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryModelsTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 3, 30)
    private fun midnight(day: LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun calendarPeriodsIncludeTodayAndHandleDaylightSavingTime() {
        assertEquals(midnight(today), HistoryPeriod.Day.start(today, zone))
        assertEquals(midnight(today.minusDays(6)), HistoryPeriod.Week.start(today, zone))
        assertEquals(midnight(today.minusDays(29)), HistoryPeriod.Month.start(today, zone))
        assertEquals(midnight(today.minusDays(364)), HistoryPeriod.Year.start(today, zone))
        assertEquals(Long.MIN_VALUE, HistoryPeriod.All.start(today, zone))
    }

    @Test
    fun activityFillsGapsAndGroupsRepeatedListensOnLocalDays() {
        val days = ListeningDays(HistoryPeriod.Week, today, zone)
        val first = today.minusDays(6)
        days.add(midnight(first) - 1, 10_000)
        days.add(midnight(first), 20_000)
        days.add(midnight(today) - 1, 30_000)
        days.add(midnight(today), 40_000)
        days.add(midnight(today) + 100_000, 50_000)
        val values = days.values()
        assertEquals(7, values.size)
        assertEquals(DailyListening(first, 20_000, 1), values.first())
        assertEquals(DailyListening(first.plusDays(1), 0, 0), values[1])
        assertEquals(DailyListening(today.minusDays(1), 30_000, 1), values[5])
        assertEquals(DailyListening(today, 90_000, 2), values.last())
        assertEquals(3, days.totals().activeDays)
        assertEquals(4, days.totals().plays)
        assertEquals(140_000L, days.totals().listenedMs)
    }

    @Test
    fun allTimeCountsOlderDaysButOnlyChartsTheLastWeek() {
        val days = ListeningDays(HistoryPeriod.All, today, zone)
        val older = midnight(today.minusDays(400))
        days.add(older, 10_000)
        days.add(older + 60_000, 20_000)
        days.add(midnight(today.minusDays(7)), 30_000)
        days.add(midnight(today.minusDays(6)), 40_000)
        val stats = days.totals()
        assertEquals(3, stats.activeDays)
        assertEquals(4, stats.plays)
        assertEquals(100_000L, stats.listenedMs)
        assertEquals(7, stats.days.size)
        assertEquals(40_000L, stats.days.sumOf { it.listenedMs })
    }

    @Test
    fun dayGroupsByLocalStartingHourAndIgnoresOtherDays() {
        val days = ListeningDays(HistoryPeriod.Day, today, zone)
        val start = midnight(today)
        val end = midnight(today.plusDays(1))
        days.add(start - 1, 100_000)
        days.add(start, 2_000)
        days.add(start + 3_599_000, 3_000)
        days.add(end - 1, 4_000)
        days.add(end, 200_000)
        val stats = days.totals()
        assertEquals(24, stats.hours.size)
        assertEquals(5_000L, stats.hours.first())
        assertEquals(4_000L, stats.hours.last())
        assertEquals(9_000L, stats.hours.sum())
        assertEquals(stats.listenedMs, stats.hours.sum())
        assertEquals(1, stats.activeDays)
    }

    @Test
    fun missingAndRepeatedHoursUseLocalClockSlots() {
        val spring = today.minusDays(1)
        val shortDay = ListeningDays(HistoryPeriod.Day, spring, zone)
        shortDay.add(midnight(spring) + 7_200_000, 5_000)
        assertEquals(0L, shortDay.totals().hours[2])
        assertEquals(5_000L, shortDay.totals().hours[3])

        val autumn = LocalDate.of(2026, 10, 25)
        val longDay = ListeningDays(HistoryPeriod.Day, autumn, zone)
        longDay.add(midnight(autumn) + 7_200_000, 6_000)
        longDay.add(midnight(autumn) + 10_800_000, 7_000)
        assertEquals(13_000L, longDay.totals().hours[2])
        assertEquals(2, longDay.totals().plays)
    }

    @Test
    fun emptyDayKeepsTwentyFourZeroHours() {
        val stats = ListeningDays(HistoryPeriod.Day, today, zone).totals()
        assertEquals(List(24) { 0L }, stats.hours)
        assertEquals(0, stats.activeDays)
    }

    @Test
    fun recordingRequiresEnabledHistoryAndNoPrivateMode() {
        val defaults = HistoryOptions()
        assertTrue(defaults.recording)
        assertFalse(defaults.copy(enabled = false).recording)
        assertFalse(defaults.copy(privateMode = true).recording)
        assertFalse(defaults.copy(enabled = false, privateMode = true).recording)
    }
}
