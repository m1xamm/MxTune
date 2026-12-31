package mxtune.app.player

import mxtune.app.data.Track

internal const val RecentTrackLimit = 10

internal fun <T> List<T>.deferRecent(recent: List<Long>, id: (T) -> Long): List<T> {
    if (size < 2 || recent.isEmpty()) return this
    val priorities = recent.takeLast(RecentTrackLimit).withIndex().associate { it.value to it.index }
    val (later, first) = partition { id(it) in priorities }
    return first + later.sortedBy { priorities[id(it)] }
}

internal fun nextLibraryQueue(tracks: List<Track>, lastId: Long, recent: List<Long>): List<Track> {
    if (tracks.none { it.id != lastId }) return emptyList()
    return tracks.shuffled().deferRecent(recent + lastId) { it.id }
}

internal data class SavedCycle(val indices: List<Int>, val position: Int)

internal fun restoreCycle(tracks: List<Track>, currentId: Long, encoded: String): SavedCycle? {
    val parts = encoded.split('|', limit = 2)
    if (parts.size != 2) return null
    val indices = tracks.indices.associateBy { tracks[it].id }
    val prefix = parts.first().split(',').mapNotNull { indices[it.toLongOrNull()] }
    val upcoming = parts.last().split(',').mapNotNull { indices[it.toLongOrNull()] }
    if (upcoming.firstOrNull() != indices[currentId] || upcoming.isEmpty()) return null
    return SavedCycle(prefix + upcoming, prefix.size)
}
