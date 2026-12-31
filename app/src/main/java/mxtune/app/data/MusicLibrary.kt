package mxtune.app.data

import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Track(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val path: String = "",
    internal val streamUri: Uri? = null,
    internal val streamLocalTrackId: Long? = null,
) {
    val uri: Uri
        get() = streamUri ?: ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

enum class PlaylistSort { NameAsc, NameDesc, TrackCount }

internal suspend fun readTrackSnapshot(query: suspend () -> List<Track>?): List<Track> = readMediaSnapshot(query)

private suspend fun <T> readMediaSnapshot(query: suspend () -> List<T>?): List<T> {
    try {
        return query() ?: throw IOException("MediaStore returned no cursor")
    } catch (error: CancellationException) {
        throw error
    } catch (error: RuntimeException) {
        throw IOException("MediaStore query failed", error)
    }
}

internal fun filterLibraryTracks(tracks: List<Track>, query: String): List<Track> {
    val term = query.trim().lowercase()
    if (term.isEmpty()) return tracks
    return tracks.filter { it.title.lowercase().contains(term) || it.artist.lowercase().contains(term) }
}

class MusicLibrary(private val context: Context) {
    suspend fun loadTracksOrNull(): List<Track>? = try {
        loadTracks()
    } catch (_: IOException) {
        null
    }

    suspend fun loadTracks(trackId: Long? = null): List<Track> = withContext(Dispatchers.IO) {
        val filters = LibraryPreferences(context).read()
        scan(trackId).filter(filters::visible).map { it.track }
    }

    internal suspend fun scan(trackId: Long? = null): List<LibraryEntry> =
        withContext(Dispatchers.IO) {
            val projection =
                arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.IS_MUSIC,
                )
            val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            readMediaSnapshot {
                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    trackId?.let { "${MediaStore.Audio.Media._ID} = ?" },
                    trackId?.let { arrayOf(it.toString()) },
                    sortOrder,
                )?.use { cursor -> readTracks(cursor) }
            }
        }

    private suspend fun readTracks(cursor: Cursor): List<LibraryEntry> {
        if (cursor.extras.getBoolean(DocumentsContract.EXTRA_LOADING)) throw IOException("MediaStore is loading")
        val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
        val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
        val musicColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_MUSIC)
        val coroutine = currentCoroutineContext()
        return buildList {
            while (cursor.moveToNext()) {
                if (size % 256 == 0) coroutine.ensureActive()
                val track = Track(
                    id = cursor.getLong(idColumn),
                    title = cursor.getString(titleColumn).orEmpty(),
                    artist = cursor.getString(artistColumn).orEmpty().let {
                        if (it == MediaStore.UNKNOWN_STRING) "" else it
                    },
                    durationMs = cursor.getLong(durationColumn).coerceAtLeast(0L),
                    path = cursor.getString(dataColumn).orEmpty(),
                )
                add(LibraryEntry(track, cursor.getLong(sizeColumn).coerceAtLeast(0L), cursor.getInt(musicColumn) != 0))
            }
            if (size != cursor.count) throw IOException("Incomplete MediaStore scan")
        }
    }
}

data class Playlist(
    val name: String,
    val trackIds: List<Long>,
    val id: String = UUID.randomUUID().toString(),
) {
    internal val memberIds by lazy { trackIds.toSet() }
}

internal class PlaylistSnapshot<T : Any>(private val parse: (String) -> T) {
    private var source: String? = null
    private var parsed: T? = null

    @Synchronized
    fun read(raw: String): T {
        if (raw == source) parsed?.let { return it }
        return parse(raw).also {
            source = raw
            parsed = it
        }
    }
}

internal fun mergeTrackIds(original: List<Long>, additions: Iterable<Long>): List<Long> {
    val seen = original.toMutableSet()
    val extra = additions.filter(seen::add)
    return if (extra.isEmpty()) original else original + extra
}

const val FAVORITES_PLAYLIST_KEY = "\u0000favorites"

internal fun applyTrackOrder(tracks: List<Track>, ids: List<Long>): List<Track> {
    if (ids.isEmpty()) return tracks
    val remaining = tracks.associateByTo(LinkedHashMap()) { it.id }
    return ids.mapNotNull { remaining.remove(it) } + remaining.values
}

internal fun reorderVisibleTracks(trackIds: List<Long>, reorderedIds: List<Long>): List<Long> {
    val visible = reorderedIds.toSet()
    if (visible.size != reorderedIds.size || trackIds.count { it in visible } != visible.size) return trackIds
    val reordered = reorderedIds.iterator()
    return trackIds.map { if (it in visible) reordered.next() else it }
}

class PlaylistStore(context: Context) {
    private val prefs = context.getSharedPreferences("playlists", Context.MODE_PRIVATE)
    private val playlistsCache = PlaylistSnapshot(::parse)
    private val favoritesCache = PlaylistSnapshot(::parseFavorites)

    fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun load(): List<Playlist> {
        val raw = prefs.getString(KEY, null)
        if (raw != null) return playlistsCache.read(raw)
        val legacy = prefs.getString(LEGACY_KEY, null) ?: return emptyList()
        val migrated = parseLegacy(legacy)
        save(migrated)
        return migrated
    }

    fun exists(name: String): Boolean = load().any { it.name == name }

    fun create(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val playlists = load()
        if (playlists.any { it.name == trimmed }) return false
        save(playlists + Playlist(trimmed, emptyList()))
        return true
    }

    fun rename(oldName: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val playlists = load()
        if (playlists.any { it.name == trimmed && it.name != oldName }) return false
        val index = playlists.indexOfFirst { it.name == oldName }
        if (index < 0) return false
        if (playlists[index].name == trimmed) return true
        save(
            playlists.mapIndexed { position, playlist ->
                if (position == index) playlist.copy(name = trimmed) else playlist
            },
        )
        return true
    }

    fun delete(name: String) {
        val playlists = load()
        if (playlists.none { it.name == name }) return
        save(playlists.filterNot { it.name == name })
    }

    fun mergeInto(targetName: String, sourceNames: Collection<String>): Boolean {
        val playlists = load()
        val target = playlists.firstOrNull { it.name == targetName } ?: return false
        val sources = sourceNames.toSet() - targetName
        if (sources.isEmpty()) return false
        val additions = playlists.asSequence().filter { it.name in sources }.flatMap { it.trackIds }
        val combined = mergeTrackIds(target.trackIds, additions.asIterable())
        val updated =
            playlists
                .filterNot { it.name in sources }
                .map { playlist ->
                    if (playlist.name == targetName) playlist.copy(trackIds = combined) else playlist
                }
        save(updated)
        return true
    }

    fun loadSort(): PlaylistSort? = PlaylistSort.entries.getOrNull(prefs.getInt(KEY_SORT, -1))

    fun saveSort(sort: PlaylistSort?) {
        prefs.edit().putInt(KEY_SORT, sort?.ordinal ?: -1).apply()
    }

    fun loadActivePlaylist(): String? = prefs.getString(KEY_ACTIVE, null)

    fun saveActivePlaylist(name: String?) {
        prefs.edit().apply {
            if (name == null) remove(KEY_ACTIVE) else putString(KEY_ACTIVE, name)
        }.apply()
    }

    fun loadFavorites(): Set<Long> {
        val raw = prefs.getString(KEY_FAVORITES, null) ?: return emptySet()
        return favoritesCache.read(raw)
    }

    private fun parseFavorites(raw: String): Set<Long> {
        return runCatching {
            val array = JSONArray(raw)
            buildSet {
                for (position in 0 until array.length()) add(array.getLong(position))
            }
        }.getOrDefault(emptySet())
    }

    fun saveFavorites(ids: Set<Long>) {
        prefs.edit().putString(KEY_FAVORITES, JSONArray(ids.toList()).toString()).apply()
    }

    internal fun restoreLists(lists: Map<String?, List<Long>>) {
        val original = load()
        val merged = mxtune.app.backup.mergePlaylists(original, lists)
        if (merged != original) save(merged)
        lists[FAVORITES_PLAYLIST_KEY]?.let { saveFavorites(loadFavorites() + it) }
        for (name in listOf(null, FAVORITES_PLAYLIST_KEY)) {
            val ids = lists[name] ?: continue
            saveBuiltInOrder(name, mergeTrackIds(loadBuiltInOrder(name), ids))
        }
    }

    fun loadBuiltInOrder(name: String?): List<Long> {
        val key = if (name == FAVORITES_PLAYLIST_KEY) KEY_FAVORITES_ORDER else KEY_ALL_TRACKS_ORDER
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { array.getLong(it) }
        }.getOrDefault(emptyList())
    }

    fun removeTrackIds(ids: Collection<Long>) {
        val idSet = ids.toSet()
        if (idSet.isEmpty()) return
        val playlists = load()
        val updated =
            playlists.map { playlist ->
                if (playlist.trackIds.any { it in idSet }) {
                    playlist.copy(trackIds = playlist.trackIds.filterNot { it in idSet })
                } else {
                    playlist
                }
            }
        if (updated != playlists) save(updated)
        val favorites = loadFavorites()
        if (favorites.any { it in idSet }) saveFavorites(favorites - idSet)
        listOf(null, FAVORITES_PLAYLIST_KEY).forEach { name ->
            val order = loadBuiltInOrder(name)
            val remaining = order.filterNot { it in idSet }
            if (remaining != order) saveBuiltInOrder(name, remaining)
        }
    }

    fun addTracks(name: String, ids: Collection<Long>) {
        update(name) { trackIds -> mergeTrackIds(trackIds, ids) }
    }

    fun removeTracks(name: String, ids: Collection<Long>) {
        val removed = ids.toSet()
        update(name) { trackIds -> trackIds.filterNot { it in removed } }
    }

    private fun saveBuiltInOrder(name: String?, ids: List<Long>) {
        val key = if (name == FAVORITES_PLAYLIST_KEY) KEY_FAVORITES_ORDER else KEY_ALL_TRACKS_ORDER
        prefs.edit().putString(key, JSONArray(ids).toString()).apply()
    }

    fun reorderTracks(name: String?, ids: List<Long>) {
        when (name) {
            null, FAVORITES_PLAYLIST_KEY -> {
                val order = mergeTrackIds(loadBuiltInOrder(name), ids)
                saveBuiltInOrder(name, reorderVisibleTracks(order, ids))
            }
            else -> update(name) { trackIds -> reorderVisibleTracks(trackIds, ids) }
        }
    }

    private fun update(name: String, transform: (List<Long>) -> List<Long>) {
        val playlists = load()
        val index = playlists.indexOfFirst { it.name == name }
        if (index < 0) return
        val updated = transform(playlists[index].trackIds)
        if (updated == playlists[index].trackIds) return
        save(
            playlists.mapIndexed { position, playlist ->
                if (position == index) playlist.copy(trackIds = updated) else playlist
            },
        )
    }

    private fun parse(raw: String): List<Playlist> =
        runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.getJSONObject(index)
                    val name = item.optString("name").trim()
                    if (name.isEmpty()) continue
                    val ids = item.optJSONArray("ids") ?: JSONArray()
                    add(
                        Playlist(
                            name = name,
                            id = item.optString("id").ifEmpty { "legacy:$name" },
                            trackIds =
                                buildList {
                                    for (position in 0 until ids.length()) add(ids.getLong(position))
                                },
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())

    private fun parseLegacy(raw: String): List<Playlist> =
        runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val name = array.optString(index).trim()
                    if (name.isNotEmpty()) add(Playlist(name, emptyList(), id = "legacy:$name"))
                }
            }
        }.getOrDefault(emptyList())

    private fun save(playlists: List<Playlist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            array.put(
                JSONObject().apply {
                    put("name", playlist.name)
                    put("ids", JSONArray(playlist.trackIds))
                    put("id", playlist.id)
                },
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "playlists_v2"
        const val LEGACY_KEY = "names"
        const val KEY_SORT = "playlist_sort"
        const val KEY_ACTIVE = "active_playlist"
        const val KEY_FAVORITES = "favorite_track_ids"
        const val KEY_ALL_TRACKS_ORDER = "all_tracks_order"
        const val KEY_FAVORITES_ORDER = "favorites_order"
    }
}
