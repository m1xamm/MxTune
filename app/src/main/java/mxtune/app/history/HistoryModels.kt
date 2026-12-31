package mxtune.app.history

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal enum class HistoryPeriod(val days: Int?) {
    Day(1), Week(7), Month(30), Year(365), All(null);

    fun start(today: LocalDate, zone: ZoneId): Long =
        days?.let { today.minusDays(it - 1L).atStartOfDay(zone).toInstant().toEpochMilli() } ?: Long.MIN_VALUE
}

internal enum class ListenThreshold { ThirtySeconds, Half, Full }

internal data class HistoryOptions(
    val enabled: Boolean = true,
    val privateMode: Boolean = false,
    val retention: HistoryPeriod = HistoryPeriod.All,
    val threshold: ListenThreshold = ListenThreshold.ThirtySeconds,
) {
    val recording get() = enabled && !privateMode
}

internal data class DailyListening(val date: LocalDate, val listenedMs: Long, val plays: Int)
internal data class RankedTrack(val title: String, val artist: String, val plays: Int)
internal data class RankedArtist(val artist: String, val plays: Int)
internal data class RecentListen(val title: String, val artist: String, val startedAt: Long, val listenedMs: Long)
internal data class ListenRecord(
    val sessionId: String,
    val title: String,
    val artist: String,
    val startedAt: Long,
    val listenedMs: Long,
)

internal data class ListeningStats(
    val listenedMs: Long = 0,
    val plays: Int = 0,
    val days: List<DailyListening> = emptyList(),
    val tracks: List<RankedTrack> = emptyList(),
    val artists: List<RankedArtist> = emptyList(),
    val recent: List<RecentListen> = emptyList(),
    val uniqueTracks: Int = 0,
    val uniqueArtists: Int = 0,
    val activeDays: Int = 0,
    val hours: List<Long> = List(24) { 0L },
)

internal class ListeningDays(private val period: HistoryPeriod, today: LocalDate, private val zone: ZoneId) {
    private val count = period.days ?: 7
    private val first = today.minusDays(count - 1L)
    private val times = LongArray(count)
    private val plays = IntArray(count)
    private val hours = LongArray(24)
    private val activeDates = mutableSetOf<LocalDate>()
    private var totalMs = 0L
    private var totalPlays = 0

    fun add(startedAt: Long, listenedMs: Long) {
        val local = Instant.ofEpochMilli(startedAt).atZone(zone)
        val day = local.toLocalDate()
        val index = (day.toEpochDay() - first.toEpochDay()).toInt()
        if (index >= count || index < 0 && period != HistoryPeriod.All) return
        totalMs += listenedMs
        totalPlays++
        activeDates.add(day)
        if (period == HistoryPeriod.Day) hours[local.hour] += listenedMs
        if (index >= 0) {
            times[index] += listenedMs
            plays[index]++
        }
    }

    fun values() = List(count) { DailyListening(first.plusDays(it.toLong()), times[it], plays[it]) }

    fun totals() = ListeningStats(
        listenedMs = totalMs,
        plays = totalPlays,
        days = values(),
        activeDays = activeDates.size,
        hours = hours.toList(),
    )
}
