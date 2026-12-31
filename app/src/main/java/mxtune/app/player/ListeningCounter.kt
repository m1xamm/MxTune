package mxtune.app.player

import mxtune.app.history.ListenThreshold

internal class ListeningCounter(
    var threshold: ListenThreshold,
    startMs: Long,
    startPositionMs: Long,
    durationMs: Long,
) {
    private val segments = mutableListOf<LongRange>()
    private var duration = durationMs
    private var lastTime = startMs
    private var lastPosition = startPositionMs
    private var wasPlaying = true
    private var listenedMs = 0L
    private var savedMs = 0L
    private var coveredMs = 0L

    fun sample(
        nowMs: Long,
        positionMs: Long,
        durationMs: Long = duration,
        playing: Boolean = true,
        beforeSeekMs: Long? = null,
        completed: Boolean = false,
        fadingOut: Boolean = false,
    ): Long? {
        if (durationMs > 0L) duration = durationMs
        if (wasPlaying) {
            if (!fadingOut) listenedMs += (nowMs - lastTime).coerceAtLeast(0L)
            if (savedMs == 0L) cover(lastPosition, beforeSeekMs ?: positionMs)
        }
        lastTime = nowMs
        lastPosition = positionMs
        wasPlaying = playing
        if (listenedMs == savedMs) return null
        if (savedMs > 0L) {
            if (playing && listenedMs - savedMs < 15_000L) return null
        } else {
            val full = duration > 0L && completed && duration - coveredMs <= minOf(250L, duration / 100)
            val qualified = when (threshold) {
                ListenThreshold.ThirtySeconds -> listenedMs >= 30_000L || full
                ListenThreshold.Half -> duration > 0L && coveredMs * 2 >= duration
                ListenThreshold.Full -> full
            }
            if (!qualified) return null
        }
        savedMs = listenedMs
        return listenedMs
    }

    private fun cover(startMs: Long, endMs: Long) {
        var start = startMs.coerceAtLeast(0L)
        var end = if (duration > 0L) minOf(endMs, duration) else endMs
        if (end <= start) return
        val iterator = segments.iterator()
        while (iterator.hasNext()) {
            val segment = iterator.next()
            if (segment.first > end || segment.last < start) continue
            start = minOf(start, segment.first)
            end = maxOf(end, segment.last)
            coveredMs -= segment.last - segment.first
            iterator.remove()
        }
        coveredMs += end - start
        segments.add(start..end)
    }
}
