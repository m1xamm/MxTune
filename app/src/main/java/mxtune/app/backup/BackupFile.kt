package mxtune.app.backup

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import mxtune.app.data.Playlist
import mxtune.app.data.Track
import mxtune.app.data.applyTrackOrder
import mxtune.app.data.mergeTrackIds
import mxtune.app.history.ListenRecord

internal data class Song(val title: String, val artist: String, val durationMs: Long)

internal data class SongList(val name: String?, val indices: List<Int>)

internal data class BackupFile(
    val settings: Map<String, Map<String, Any>>?,
    val songs: List<Song>,
    val lists: List<SongList>,
    val listens: List<ListenRecord>? = null,
) {
    fun select(includeSettings: Boolean, names: Set<String?>, includeListens: Boolean = false): BackupFile {
        val remap = linkedMapOf<Int, Int>()
        val selected = lists.filter { it.name in names }.map { list ->
            SongList(list.name, list.indices.map { remap.getOrPut(it) { remap.size } })
        }
        return BackupFile(
            settings.takeIf { includeSettings },
            remap.keys.map(songs::get),
            selected,
            listens.takeIf { includeListens },
        )
    }

    fun resolved(ids: Map<Song, Long>): Map<String?, List<Long>> =
        lists.associate { list -> list.name to list.indices.mapNotNull { ids[songs[it]] }.distinct() }
}

internal fun musicSnapshot(
    tracks: List<Track>,
    playlists: List<Playlist>,
    favorites: Set<Long>,
    allOrder: List<Long>,
    favoriteOrder: List<Long>,
): BackupFile {
    val ordered = applyTrackOrder(tracks, allOrder)
    val positions = ordered.withIndex().associate { it.value.id to it.index }
    val loved = applyTrackOrder(tracks.filter { it.id in favorites }, favoriteOrder)
    val lists = buildList {
        add(SongList(null, ordered.indices.toList()))
        add(SongList(FAVORITES_PLAYLIST_KEY, loved.map { positions.getValue(it.id) }))
        for (playlist in playlists) add(SongList(playlist.name, playlist.trackIds.mapNotNull(positions::get)))
    }
    val songs = ordered.map { track ->
        val title = track.title.ifBlank { track.path.substringAfterLast('/').substringBeforeLast('.') }
        Song(title, track.artist, track.durationMs)
    }
    return BackupFile(null, songs, lists)
}

internal fun mergePlaylists(current: List<Playlist>, restored: Map<String?, List<Long>>): List<Playlist> {
    val remaining = restored.toMutableMap()
    remaining.remove(null)
    remaining.remove(FAVORITES_PLAYLIST_KEY)
    val merged = current.map { list ->
        val ids = remaining.remove(list.name) ?: return@map list
        list.copy(trackIds = mergeTrackIds(list.trackIds, ids))
    }
    return merged + remaining.map { (name, ids) -> Playlist(requireNotNull(name), ids) }
}

private const val Magic = "MxTune"
private const val Version = 2
private const val MaxBytes = 32 * 1024 * 1024
private const val MaxSongs = 100_000
private const val MaxLists = 10_000
private const val MaxEntries = 1_000_000
private const val MaxListens = 1_000_000
private const val MaxTextLength = 2048

internal fun BackupFile.writeTo(output: OutputStream) {
    require(settings != null || lists.isNotEmpty() || listens != null)
    require(songs.size <= MaxSongs && lists.size <= MaxLists && lists.sumOf { it.indices.size.toLong() } <= MaxEntries)
    require((listens?.size ?: 0) <= MaxListens)
    DataOutputStream(GZIPOutputStream(output.buffered())).use { data ->
        data.writeUTF(Magic)
        data.writeInt(Version)
        data.writeBoolean(settings != null)
        if (settings != null) data.writeSettings(settings)
        data.writeInt(songs.size)
        for (song in songs) {
            require(song.title.isNotBlank() && song.title.length <= MaxTextLength && song.artist.length <= MaxTextLength)
            data.writeUTF(song.title)
            data.writeUTF(song.artist)
            data.writeLong(song.durationMs)
            require(data.size() <= MaxBytes)
        }
        data.writeInt(lists.size)
        for (list in lists) {
            data.writeUTF(list.name.orEmpty())
            data.writeInt(list.indices.size)
            list.indices.forEach(data::writeInt)
        }
        data.writeBoolean(listens != null)
        if (listens != null) {
            data.writeInt(listens.size)
            for (listen in listens) {
                require(
                    listen.sessionId.isNotBlank() && listen.sessionId.length <= MaxTextLength &&
                        listen.title.length <= MaxTextLength && listen.artist.length <= MaxTextLength &&
                        listen.startedAt >= 0 && listen.listenedMs > 0,
                )
                data.writeUTF(listen.sessionId)
                data.writeUTF(listen.title)
                data.writeUTF(listen.artist)
                data.writeLong(listen.startedAt)
                data.writeLong(listen.listenedMs)
                require(data.size() <= MaxBytes)
            }
        }
        require(data.size() <= MaxBytes)
    }
}

internal fun readBackup(input: InputStream): BackupFile {
    val bytes = ByteArrayOutputStream()
    GZIPInputStream(input.buffered()).use { gzip ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = gzip.read(buffer)
            if (count < 0) break
            require(bytes.size() + count <= MaxBytes)
            bytes.write(buffer, 0, count)
        }
    }
    return DataInputStream(bytes.toByteArray().inputStream()).use { data ->
        require(data.readUTF() == Magic)
        val version = data.readInt()
        require(version in 1..Version)
        val settings = if (data.readBoolean()) data.readSettings() else null
        val songs = List(data.readInt().also { require(it in 0..MaxSongs) }) {
            Song(data.readUTF(), data.readUTF(), data.readLong()).also {
                require(
                    it.title.isNotBlank() && it.title.length <= MaxTextLength &&
                        it.artist.length <= MaxTextLength && it.durationMs >= 0,
                )
            }
        }
        val seen = mutableSetOf<String?>()
        var remaining = MaxEntries
        val lists = List(data.readInt().also { require(it in 0..MaxLists) }) {
            val name = data.readUTF().ifEmpty { null }
            require(name == null || name == FAVORITES_PLAYLIST_KEY ||
                name.isNotBlank() && name == name.trim() && '\u0000' !in name)
            require(seen.add(name))
            val count = data.readInt()
            require(count in 0..minOf(remaining, songs.size))
            remaining -= count
            SongList(name, List(count) { data.readInt().also { require(it in songs.indices) } })
        }
        val listens = if (version >= 2 && data.readBoolean()) {
            val seenIds = mutableSetOf<String>()
            List(data.readInt().also { require(it in 0..MaxListens) }) {
                val sessionId = data.readUTF()
                val title = data.readUTF()
                val artist = data.readUTF()
                val startedAt = data.readLong()
                val listenedMs = data.readLong()
                require(
                    sessionId.isNotBlank() && sessionId.length <= MaxTextLength && seenIds.add(sessionId) &&
                        title.length <= MaxTextLength && artist.length <= MaxTextLength &&
                        startedAt >= 0 && listenedMs > 0,
                )
                ListenRecord(sessionId, title, artist, startedAt, listenedMs)
            }
        } else null
        require(data.read() == -1 && (settings != null || lists.isNotEmpty() || listens != null))
        BackupFile(settings, songs, lists, listens)
    }
}
