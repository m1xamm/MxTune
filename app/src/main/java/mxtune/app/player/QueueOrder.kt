package mxtune.app.player

import androidx.media3.common.Player
import mxtune.app.data.Track
import kotlin.random.Random

enum class QueueSort { NameAsc, NameDesc, Artist, Duration }

internal fun moveQueueItems(before: List<Track>, after: List<Track>, move: (Int, Int) -> Unit) {
    if (before.size != after.size) return
    val first = before.indices.firstOrNull { before[it].id != after[it].id } ?: return
    val last = before.indices.last { before[it].id != after[it].id }
    if (before[first].id == after[last].id &&
        (first until last).all { before[it + 1].id == after[it].id }
    ) {
        move(first, last)
        return
    }
    if (before[last].id == after[first].id &&
        (first until last).all { before[it].id == after[it + 1].id }
    ) {
        move(last, first)
        return
    }
    val ids = before.map { it.id }.toMutableList()
    for (target in first..last) {
        val id = after[target].id
        if (ids[target] == id) continue
        val from = (target + 1..last).firstOrNull { ids[it] == id } ?: return
        move(from, target)
        ids.add(target, ids.removeAt(from))
    }
}

fun nextRepeatMode(current: Int): Int =
    when (current) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }

fun stepIndex(current: Int, size: Int, step: Int, wrap: Boolean): Int {
    if (size <= 0) return -1
    val next = current.coerceIn(0, size - 1) + step
    return when {
        next in 0 until size -> next
        wrap -> (next % size + size) % size
        else -> -1
    }
}

fun sortQueue(tracks: List<Track>, sort: QueueSort): List<Track> =
    when (sort) {
        QueueSort.NameAsc ->
            tracks.sortedWith(
                compareBy<Track> { it.title.lowercase() }.thenBy { it.artist.lowercase() },
            )
        QueueSort.NameDesc ->
            tracks.sortedWith(
                compareByDescending<Track> { it.title.lowercase() }
                    .thenByDescending { it.artist.lowercase() },
            )
        QueueSort.Artist ->
            tracks.sortedWith(
                compareBy<Track> { it.artist.lowercase() }.thenBy { it.title.lowercase() },
            )
        QueueSort.Duration ->
            tracks.sortedWith(
                compareBy<Track> { it.durationMs }.thenBy { it.title.lowercase() },
            )
    }

fun shuffleQueue(tracks: List<Track>, random: Random = Random.Default): List<Track> {
    if (tracks.size < 2) return tracks
    repeat(8) {
        val candidate = tracks.shuffled(random)
        if (candidate != tracks) return candidate
    }
    return tracks.reversed()
}
