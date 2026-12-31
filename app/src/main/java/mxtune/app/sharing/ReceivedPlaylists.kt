package mxtune.app.sharing

import android.content.Context
import computer.iroh.IrohAndroid
import java.io.IOException
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import mxtune.app.data.Track

internal enum class ReceivedPlaylistStatus { Loading, Available, Offline, Closed }

internal data class ReceivedPlaylist(
    val invitation: PlaylistInvitation,
    val name: String = "",
    val status: ReceivedPlaylistStatus = ReceivedPlaylistStatus.Loading,
    val tracks: List<SharedPlaylistTrack> = emptyList(),
) {
    val target get() = invitation.target
    val id get() = "${target.endpointId}:${target.shareId}"
    val nickname get() = invitation.nickname
}

internal class SharedPlaybackIds(target: PlaylistShareTarget) {
    private val namespace = UUID.nameUUIDFromBytes(
        "${target.endpointId}:${target.shareId}".encodeToByteArray(),
    ).leastSignificantBits

    operator fun get(trackId: Long): Long = namespace xor trackId
}

internal fun ReceivedPlaylist.playbackTracks(localTracks: List<Track>): List<Track> {
    val ids = SharedPlaybackIds(target)
    val byMetadata = localTracks.filter { it.artist.isNotBlank() && it.durationMs > 0 }
        .groupBy { it.title.normalizedMetadata() to it.artist.normalizedMetadata() }
    return tracks.map { track ->
        val candidates = byMetadata[track.title.normalizedMetadata() to track.artist.normalizedMetadata()].orEmpty()
        val localTrack = candidates.singleOrNull {
            track.durationMs > 0 && kotlin.math.abs(it.durationMs - track.durationMs) <= 1_000
        }
        Track(
            id = ids[track.id],
            title = track.title,
            artist = track.artist,
            durationMs = track.durationMs,
            streamUri = IrohTrackReference(target, track.id).toUri(),
            streamLocalTrackId = localTrack?.id,
        )
    }
}

private fun String.normalizedMetadata(): String = trim().lowercase(Locale.ROOT)

internal class ReceivedPlaylists(private val context: Context) {
    private val prefs = context.getSharedPreferences("received_playlists", Context.MODE_PRIVATE)
    private val mutableEntries = MutableStateFlow(load())
    private val limits = Semaphore(4)
    val entries = mutableEntries.asStateFlow()

    fun add(invitation: PlaylistInvitation): ReceivedPlaylist {
        val existing = entries.value.firstOrNull { it.target == invitation.target }
        if (existing != null) return existing
        val entry = ReceivedPlaylist(invitation)
        mutableEntries.value = entries.value + entry
        save()
        return entry
    }

    fun remove(id: String) {
        mutableEntries.value = entries.value.filterNot { it.id == id }
        save()
    }

    suspend fun refresh(ids: Set<String>) {
        val pending = entries.value.filter { it.id in ids && it.status != ReceivedPlaylistStatus.Closed }
        if (pending.isEmpty()) return
        val results = withContext(Dispatchers.IO) {
            try {
                IrohAndroid.installAndroidContext(context.applicationContext)
                val peer = IrohPlaylistTransport.bind()
                try {
                    supervisorScope {
                        pending.map { entry ->
                            async {
                                limits.withPermit { resolve(peer, entry) }
                            }
                        }.awaitAll()
                    }
                } finally {
                    peer.shutdown()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                pending.map { it.copy(status = ReceivedPlaylistStatus.Offline, tracks = emptyList()) }
            }
        }
        val byId = results.associateBy { it.id }
        val before = entries.value
        mutableEntries.update { list -> list.map { byId[it.id] ?: it } }
        if (before.map { it.name to it.status.durable() } != entries.value.map { it.name to it.status.durable() }) save()
    }

    private suspend fun resolve(peer: IrohPlaylistTransport, entry: ReceivedPlaylist): ReceivedPlaylist {
        return try {
            val playlist = peer.playlist(entry.target)
            entry.copy(name = playlist.name, status = ReceivedPlaylistStatus.Available, tracks = playlist.tracks)
        } catch (e: PlaylistShareException) {
            val status = if (e.failure == PlaylistShareFailure.Closed) ReceivedPlaylistStatus.Closed
            else ReceivedPlaylistStatus.Offline
            entry.copy(status = status, tracks = emptyList())
        } catch (_: TimeoutCancellationException) {
            entry.copy(status = ReceivedPlaylistStatus.Offline, tracks = emptyList())
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            entry.copy(status = ReceivedPlaylistStatus.Offline, tracks = emptyList())
        } catch (_: computer.iroh.IrohException) {
            entry.copy(status = ReceivedPlaylistStatus.Offline, tracks = emptyList())
        }
    }

    private fun load(): List<ReceivedPlaylist> {
        val array = runCatching { JSONArray(prefs.getString("entries", "[]")) }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { index ->
            runCatching {
                val item = array.getJSONObject(index)
                val target = PlaylistShareTarget(item.getString("endpoint"), UUID.fromString(item.getString("share")))
                val invitation = PlaylistInvitation(target, item.getString("nickname"))
                val status = if (item.optBoolean("closed")) ReceivedPlaylistStatus.Closed else ReceivedPlaylistStatus.Loading
                ReceivedPlaylist(invitation, item.optString("name"), status)
            }.getOrNull()
        }.distinctBy { it.id }
    }

    private fun save() {
        val array = JSONArray()
        for (entry in entries.value) {
            array.put(
                JSONObject()
                    .put("endpoint", entry.target.endpointId)
                    .put("share", entry.target.shareId.toString())
                    .put("nickname", entry.nickname)
                    .put("name", entry.name)
                    .put("closed", entry.status.durable()),
            )
        }
        prefs.edit().putString("entries", array.toString()).apply()
    }

    private fun ReceivedPlaylistStatus.durable() = this == ReceivedPlaylistStatus.Closed
}
