package mxtune.app.sharing

import android.content.ContentUris
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.provider.MediaStore
import android.util.AtomicFile
import android.util.LruCache
import androidx.compose.ui.graphics.asAndroidBitmap
import computer.iroh.IrohAndroid
import computer.iroh.SecretKey
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.data.AlbumArt
import mxtune.app.data.FAVORITES_PLAYLIST_KEY
import mxtune.app.data.LibraryEntry
import mxtune.app.data.LibraryPreferences
import mxtune.app.data.MusicLibrary
import mxtune.app.data.PlaylistStore
import org.json.JSONObject

internal data class HostedPlaylistShare(val id: UUID, val playlistId: String, val nickname: String)

internal const val ALL_TRACKS_SHARE_KEY = "\u0000all_tracks"

internal class LocalPlaylistShares(
    context: Context,
    private val sharingAllowed: () -> Boolean = { true },
) : PlaylistShareCatalog {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("playlist_shares", Context.MODE_PRIVATE)
    private val playlists = PlaylistStore(app)
    private val library = MusicLibrary(app)
    private val sources = LibraryPreferences(app)
    private val opened = LruCache<Long, LibraryEntry>(128)
    private val keyFile = File(app.noBackupFilesDir, "playlist_endpoint")
    private val publicationIds = LruCache<String, String>(32)

    fun hasIdentity(): Boolean = keyFile.exists()

    fun observePublications(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        playlists.observe(listener)
        sources.observe(listener)
    }

    fun publications(): List<HostedPlaylistShare> {
        val playlistIds = playlists.load().mapTo(hashSetOf(ALL_TRACKS_SHARE_KEY, FAVORITES_PLAYLIST_KEY)) { it.id }
        return prefs.all.mapNotNull { (id, value) ->
            (value as? String)?.let { decodePublication(id, it) }?.takeIf { it.playlistId in playlistIds }
        }
    }

    suspend fun bind(): IrohPlaylistTransport = withContext(Dispatchers.IO) {
        IrohAndroid.installAndroidContext(app)
        IrohPlaylistTransport.bind(readOrCreateKey())
    }

    suspend fun publish(playlistId: String, nickname: String): HostedPlaylistShare = withContext(Dispatchers.IO) {
        val name = nickname.trim()
        require(name.isNotEmpty())
        synchronized(ShareLock) {
            require(playlistId == ALL_TRACKS_SHARE_KEY || playlistId == FAVORITES_PLAYLIST_KEY ||
                playlists.load().any { it.id == playlistId })
            val existing = prefs.all.firstNotNullOfOrNull { (id, value) ->
                (value as? String)?.let { decodePublication(id, it) }?.takeIf { it.playlistId == playlistId }
            }
            if (existing?.nickname == name) {
                existing
            } else {
                val id = existing?.id ?: UUID.randomUUID()
                val record = JSONObject().put("playlistId", playlistId).put("nickname", name).toString()
                if (!prefs.edit().putString(id.toString(), record).commit()) {
                    throw IOException("Could not save playlist share")
                }
                HostedPlaylistShare(id, playlistId, name)
            }
        }
    }

    suspend fun revoke(shareId: UUID) = withContext(Dispatchers.IO) {
        synchronized(ShareLock) {
            if (!prefs.edit().remove(shareId.toString()).commit()) {
                throw IOException("Could not close playlist share")
            }
        }
    }

    override suspend fun playlist(shareId: UUID): SharedPlaylist {
        val playlistId = playlistId(shareId)
        val name = when (playlistId) {
            ALL_TRACKS_SHARE_KEY -> app.getString(R.string.playlists_all_tracks)
            FAVORITES_PLAYLIST_KEY -> app.getString(R.string.playlists_favorites)
            else -> playlists.load().firstOrNull { it.id == playlistId }?.name
                ?: throw PlaylistShareException(PlaylistShareFailure.Closed)
        }
        val ids = trackIds(shareId)
        val entries = library.scan()
        val filters = sources.read()
        val root = if (ids == null) sources.music else null
        val tracks = entries.mapNotNull { if (filters.shareable(it, root)) it.track else null }
        val available = if (ids == null) tracks else tracks.associateBy { it.id }.let { byId -> ids.mapNotNull(byId::get) }
        return SharedPlaylist(name, available.map { SharedPlaylistTrack(it.id, it.title, it.artist, it.durationMs) })
    }

    override suspend fun openTrack(shareId: UUID, trackId: Long): SharedPlaylistAudio {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, trackId)
        try {
            verifyTrack(shareId, trackId)
            val file = app.contentResolver.openAssetFileDescriptor(uri, "r")
                ?: throw PlaylistShareException(PlaylistShareFailure.TrackUnavailable)
            try {
                checkTrackAccess(shareId, trackId)
                return SharedPlaylistAudio(file.createInputStream(), file.length)
            } catch (error: Exception) {
                file.close()
                throw error
            }
        } catch (_: FileNotFoundException) {
            throw PlaylistShareException(PlaylistShareFailure.TrackUnavailable)
        } catch (_: SecurityException) {
            throw PlaylistShareException(PlaylistShareFailure.TrackUnavailable)
        }
    }

    override suspend fun artwork(shareId: UUID, trackId: Long): ByteArray? {
        verifyTrack(shareId, trackId)
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, trackId)
        val bitmap = AlbumArt.load(app, uri)?.asAndroidBitmap() ?: return null
        val bytes = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 82, bytes)) return null
        checkTrackAccess(shareId, trackId)
        return bytes.toByteArray()
    }

    private suspend fun verifyTrack(shareId: UUID, trackId: Long) {
        val entry = library.scan(trackId).singleOrNull()
            ?: throw PlaylistShareException(PlaylistShareFailure.TrackUnavailable)
        opened.put(trackId, entry)
        checkTrackAccess(shareId, trackId)
    }

    override fun checkTrackAccess(shareId: UUID, trackId: Long) {
        val ids = trackIds(shareId, forLookup = true)
        val entry = opened.get(trackId) ?: throw PlaylistShareException(PlaylistShareFailure.TrackUnavailable)
        val root = if (ids == null) sources.music else null
        if ((ids != null && trackId !in ids) || !sources.read().shareable(entry, root)) {
            throw PlaylistShareException(PlaylistShareFailure.TrackUnavailable)
        }
    }

    private fun playlistId(shareId: UUID): String {
        if (!sharingAllowed()) throw IOException("Playlist sharing is paused")
        val record = prefs.getString(shareId.toString(), null)
            ?: throw PlaylistShareException(PlaylistShareFailure.Closed)
        publicationIds.get(record)?.let { return it }
        return decodePublication(shareId.toString(), record)?.playlistId?.also { publicationIds.put(record, it) }
            ?: throw PlaylistShareException(PlaylistShareFailure.Closed)
    }

    private fun trackIds(shareId: UUID, forLookup: Boolean = false): Collection<Long>? {
        return when (val playlistId = playlistId(shareId)) {
            ALL_TRACKS_SHARE_KEY -> null
            FAVORITES_PLAYLIST_KEY -> playlists.loadFavorites()
            else -> {
                val playlist = playlists.load().firstOrNull { it.id == playlistId }
                    ?: throw PlaylistShareException(PlaylistShareFailure.Closed)
                if (forLookup) playlist.memberIds else playlist.trackIds
            }
        }
    }

    private fun decodePublication(id: String, record: String): HostedPlaylistShare? = runCatching {
        val data = JSONObject(record)
        HostedPlaylistShare(UUID.fromString(id), data.getString("playlistId"), data.getString("nickname"))
    }.getOrNull()

    private fun readOrCreateKey(): ByteArray = synchronized(ShareLock) {
        val key = AtomicFile(keyFile)
        try {
            key.readFully().also { if (it.size != 32) throw IOException("Invalid playlist identity") }
        } catch (_: FileNotFoundException) {
            val secret = SecretKey.generate().use { it.toBytes() }
            val output = key.startWrite()
            try {
                output.write(secret)
                key.finishWrite(output)
            } catch (error: IOException) {
                key.failWrite(output)
                throw error
            }
            secret
        }
    }

    private companion object {
        val ShareLock = Any()
    }
}
