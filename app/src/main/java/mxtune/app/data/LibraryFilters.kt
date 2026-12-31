package mxtune.app.data

import android.content.Context
import android.os.Environment
import java.io.File

internal data class LibraryEntry(val track: Track, val bytes: Long, val music: Boolean) {
    val folder = track.path.substringBeforeLast('/', "")
}

internal data class LibraryFilters(
    val folders: Set<String>,
    val wholeDevice: Boolean = false,
    val excluded: Set<String> = emptySet(),
    val allAudio: Boolean = false,
    val minimumSeconds: Int = 0,
    val hidden: Set<Long> = emptySet(),
    val automatic: Boolean = true,
) {
    fun accepts(entry: LibraryEntry): Boolean =
        (allAudio || entry.music) &&
            entry.track.durationMs >= minimumSeconds * 1000L &&
            (wholeDevice || entry.folder.inside(folders)) &&
            !entry.folder.inside(excluded)

    fun visible(entry: LibraryEntry): Boolean = entry.track.id !in hidden && accepts(entry)

    fun shareable(entry: LibraryEntry, musicFolder: String?): Boolean =
        visible(entry) && (musicFolder == null || entry.music &&
            (entry.folder == musicFolder || entry.folder.startsWith("$musicFolder/")))
}

internal fun String.inside(roots: Set<String>): Boolean {
    if (roots.isEmpty()) return false
    var path = this
    while (path.isNotEmpty()) {
        if (path in roots) return true
        path = path.substringBeforeLast('/', "")
    }
    return false
}

internal class LibraryPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("library_filters", Context.MODE_PRIVATE)
    val storage = Environment.getExternalStorageDirectory().absolutePath
    val music = File(storage, Environment.DIRECTORY_MUSIC).absolutePath

    fun observe(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun read() = LibraryFilters(
        folders = prefs.getStringSet("folders", null) ?: setOf(music),
        wholeDevice = prefs.getBoolean("whole_device", false),
        excluded = prefs.getStringSet("excluded", null).orEmpty(),
        allAudio = prefs.getBoolean("all_audio", false),
        minimumSeconds = prefs.getInt("minimum", 0).coerceIn(0, 180),
        hidden = prefs.getStringSet("hidden", null).orEmpty().mapNotNullTo(mutableSetOf()) { it.toLongOrNull() },
        automatic = prefs.getBoolean("automatic", true),
    )

    fun save(filters: LibraryFilters) {
        prefs.edit()
            .putStringSet("folders", filters.folders)
            .putBoolean("whole_device", filters.wholeDevice)
            .putStringSet("excluded", filters.excluded)
            .putBoolean("all_audio", filters.allAudio)
            .putInt("minimum", filters.minimumSeconds)
            .putStringSet("hidden", filters.hidden.mapTo(mutableSetOf()) { it.toString() })
            .putBoolean("automatic", filters.automatic)
            .apply()
    }
}

internal data class LibraryStats(val count: Int, val durationMs: Long, val bytes: Long, val hidden: Int)

internal fun libraryStats(entries: List<LibraryEntry>, filters: LibraryFilters): LibraryStats {
    var count = 0
    var duration = 0L
    var bytes = 0L
    var hidden = 0
    for (entry in entries) {
        if (!filters.accepts(entry)) continue
        if (entry.track.id in filters.hidden) {
            hidden++
            continue
        }
        count++
        duration += entry.track.durationMs
        bytes += entry.bytes
    }
    return LibraryStats(count, duration, bytes, hidden)
}

private val whitespace = Regex("\\s+")
private fun String.duplicateKey() = trim().lowercase().replace(whitespace, " ")

internal fun duplicateGroups(entries: List<LibraryEntry>): List<List<LibraryEntry>> {
    val songs = entries.filter { it.track.title.isNotBlank() && it.track.durationMs > 0 }
        .groupBy { it.track.title.duplicateKey() to it.track.artist.duplicateKey() }
    return buildList {
        for (copies in songs.values) {
            if (copies.size < 2) continue
            val sorted = copies.sortedBy { it.track.durationMs }
            var first = 0
            for (last in sorted.indices) {
                if (sorted[last].track.durationMs - sorted[first].track.durationMs <= 2000L) continue
                if (last - first > 1) add(sorted.subList(first, last))
                while (sorted[last].track.durationMs - sorted[first].track.durationMs > 2000L) first++
            }
            if (sorted.size - first > 1) add(sorted.subList(first, sorted.size))
        }
    }
}
