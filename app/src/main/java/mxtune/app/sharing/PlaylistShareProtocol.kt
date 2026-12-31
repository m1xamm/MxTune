package mxtune.app.sharing

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.UUID

internal data class PlaylistShareTarget(val endpointId: String, val shareId: UUID)

internal data class SharedPlaylist(val name: String, val tracks: List<SharedPlaylistTrack>)

internal data class SharedPlaylistTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val durationMs: Long,
)

internal enum class PlaylistShareFailure(val code: Byte) {
    Closed(1),
    TrackUnavailable(2),
    InvalidRange(3),
    CatalogTooLarge(4),
}

internal class PlaylistShareException(val failure: PlaylistShareFailure) : IOException(failure.name)

internal interface PlaylistShareCatalog {
    suspend fun playlist(shareId: UUID): SharedPlaylist

    suspend fun openTrack(shareId: UUID, trackId: Long): SharedPlaylistAudio

    suspend fun artwork(shareId: UUID, trackId: Long): ByteArray? = null

    fun checkTrackAccess(shareId: UUID, trackId: Long)
}

internal class SharedPlaylistAudio(val input: InputStream, val length: Long) : AutoCloseable {
    override fun close() = input.close()
}

internal sealed interface PlaylistShareRequest {
    val shareId: UUID

    data class ListTracks(override val shareId: UUID) : PlaylistShareRequest
    data class ReadArtwork(override val shareId: UUID, val trackId: Long) : PlaylistShareRequest

    data class ReadTrack(
        override val shareId: UUID,
        val trackId: Long,
        val offset: Long,
        val length: Long,
    ) : PlaylistShareRequest
}

internal object PlaylistShareProtocol {
    val alpn = "mxtune/playlist/1".encodeToByteArray()
    const val UnknownLength = -1L
    const val Success: Byte = 0
    const val ChunkSize = 64 * 1024
    const val CatalogLimit = 8 * 1024 * 1024
    const val ArtworkLimit = 512 * 1024
    private const val MaxTracks = 100_000
    private const val MaxTextLength = 4096
    private const val ListTracks: Byte = 1
    private const val ReadTrack: Byte = 2
    private const val ReadArtwork: Byte = 3
    private const val IdSize = 16
    private const val RangeSize = 24
    private const val MaxRequestSize = 1 + IdSize + RangeSize

    val requestLimit = MaxRequestSize.toUInt()

    fun encodeRequest(request: PlaylistShareRequest): ByteArray {
        val (operation, size) = when (request) {
            is PlaylistShareRequest.ListTracks -> ListTracks to (1 + IdSize)
            is PlaylistShareRequest.ReadArtwork -> ReadArtwork to (1 + IdSize + Long.SIZE_BYTES)
            is PlaylistShareRequest.ReadTrack -> ReadTrack to MaxRequestSize
        }
        return ByteBuffer.allocate(size).apply {
            put(operation)
            putLong(request.shareId.mostSignificantBits)
            putLong(request.shareId.leastSignificantBits)
            if (request is PlaylistShareRequest.ReadTrack) {
                putLong(request.trackId)
                putLong(request.offset)
                putLong(request.length)
            }
            if (request is PlaylistShareRequest.ReadArtwork) putLong(request.trackId)
        }.array()
    }

    fun decodeRequest(bytes: ByteArray): PlaylistShareRequest {
        if (bytes.size < 1 + IdSize) throw IOException("Incomplete playlist request")
        val buffer = ByteBuffer.wrap(bytes)
        val operation = buffer.get()
        val shareId = UUID(buffer.long, buffer.long)
        return when {
            operation == ListTracks && !buffer.hasRemaining() -> PlaylistShareRequest.ListTracks(shareId)
            operation == ReadArtwork && buffer.remaining() == Long.SIZE_BYTES ->
                PlaylistShareRequest.ReadArtwork(shareId, buffer.long)
            operation == ReadTrack && buffer.remaining() == RangeSize ->
                PlaylistShareRequest.ReadTrack(shareId, buffer.long, buffer.long, buffer.long)
            else -> throw IOException("Invalid playlist request")
        }
    }

    fun encodePlaylist(playlist: SharedPlaylist): ByteArray {
        val tracks = playlist.tracks
        if (tracks.size > MaxTracks) throw PlaylistShareException(PlaylistShareFailure.CatalogTooLarge)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { output ->
            output.writeUTF(playlist.name.take(MaxTextLength))
            output.writeInt(tracks.size)
            tracks.forEach { track ->
                output.writeLong(track.id)
                output.writeUTF(track.title.take(MaxTextLength))
                output.writeUTF(track.artist.take(MaxTextLength))
                output.writeLong(track.durationMs)
                if (bytes.size() > CatalogLimit) {
                    throw PlaylistShareException(PlaylistShareFailure.CatalogTooLarge)
                }
            }
        }
        return bytes.toByteArray()
    }

    fun decodePlaylist(bytes: ByteArray): SharedPlaylist =
        DataInputStream(bytes.inputStream()).use { input ->
            if (bytes.size > CatalogLimit) throw IOException("Playlist exceeds size limit")
            val name = input.readUTF()
            if (name.isBlank() || name.length > MaxTextLength) throw IOException("Invalid playlist name")
            val count = input.readInt()
            if (count !in 0..MaxTracks || count > input.available() / 20) {
                throw IOException("Invalid playlist track count")
            }
            val seen = HashSet<Long>(count)
            val tracks = buildList {
                repeat(count) {
                    val id = input.readLong()
                    val title = input.readUTF()
                    val artist = input.readUTF()
                    val duration = input.readLong()
                    if (id < 0 || title.length > MaxTextLength || artist.length > MaxTextLength) {
                        throw IOException("Invalid playlist track")
                    }
                    if (seen.add(id)) add(SharedPlaylistTrack(id, title, artist, duration.coerceAtLeast(0L)))
                }
            }
            if (input.available() != 0) throw IOException("Unexpected playlist data")
            SharedPlaylist(name, tracks)
        }

    fun checkStatus(code: Byte) {
        if (code == Success) return
        val failure = PlaylistShareFailure.entries.find { it.code == code }
            ?: throw IOException("Unknown playlist response")
        throw PlaylistShareException(failure)
    }
}
