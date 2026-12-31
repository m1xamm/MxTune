package mxtune.app.sharing

import computer.iroh.Connection
import computer.iroh.Endpoint
import computer.iroh.EndpointAddr
import computer.iroh.EndpointId
import computer.iroh.EndpointOptions
import computer.iroh.IrohException
import computer.iroh.RecvStream
import computer.iroh.SendStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val ConnectionTimeoutMs = 20_000L
private const val StreamTimeoutMs = 15_000L
private const val ConcurrentRequests = 12

internal class IrohPlaylistTransport private constructor(private val endpoint: Endpoint) {
    val endpointId: String
        get() = endpoint.id().use { it.toString() }

    suspend fun awaitRelay() = withTimeout(ConnectionTimeoutMs) { endpoint.online() }

    suspend fun shutdown() = withContext(NonCancellable) {
        endpoint.use { it.shutdown() }
    }

    suspend fun serve(catalog: PlaylistShareCatalog): Unit = coroutineScope {
        val requests = Semaphore(ConcurrentRequests)
        while (true) {
            val incoming = endpoint.acceptNext() ?: break
            if (!requests.tryAcquire()) {
                incoming.use { it.refuse() }
                continue
            }
            launch(Dispatchers.IO) {
                try {
                    incoming.use {
                        withTimeout(ConnectionTimeoutMs) {
                            it.accept().use { handshake -> handshake.connect() }
                        }.use { connection ->
                            try {
                                serveRequest(connection, catalog)
                            } finally {
                                connection.close(0, byteArrayOf())
                            }
                        }
                    }
                } catch (_: IrohException) {
                } catch (_: IOException) {
                } catch (_: TimeoutCancellationException) {
                } finally {
                    requests.release()
                }
            }
        }
    }

    suspend fun playlist(target: PlaylistShareTarget): SharedPlaylist =
        request(target, PlaylistShareRequest.ListTracks(target.shareId)) { receive ->
            val data = withTimeout(StreamTimeoutMs) {
                receive.readToEnd(PlaylistShareProtocol.CatalogLimit.toUInt())
            }
            PlaylistShareProtocol.decodePlaylist(data)
        }

    suspend fun artwork(target: PlaylistShareTarget, trackId: Long): ByteArray =
        request(target, PlaylistShareRequest.ReadArtwork(target.shareId, trackId)) { receive ->
            withTimeout(StreamTimeoutMs) { receive.readToEnd(PlaylistShareProtocol.ArtworkLimit.toUInt()) }
        }

    suspend fun <T> readTrack(
        target: PlaylistShareTarget,
        trackId: Long,
        offset: Long = 0,
        length: Long = PlaylistShareProtocol.UnknownLength,
        consume: suspend (SharedPlaylistStream) -> T,
    ): T = request(target, PlaylistShareRequest.ReadTrack(target.shareId, trackId, offset, length)) { receive ->
        val size = withTimeout(StreamTimeoutMs) { ByteBuffer.wrap(receive.readExact(8u)).long }
        if (size < PlaylistShareProtocol.UnknownLength) throw IOException("Invalid audio length")
        consume(SharedPlaylistStream(receive, size))
    }

    private suspend fun <T> request(
        target: PlaylistShareTarget,
        request: PlaylistShareRequest,
        consume: suspend (RecvStream) -> T,
    ): T = EndpointId.fromString(target.endpointId).use { id ->
        EndpointAddr(id, null, emptyList()).use { address ->
            withTimeout(ConnectionTimeoutMs) {
                endpoint.connect(address, PlaylistShareProtocol.alpn)
            }.use { connection ->
                try {
                    connection.openBi().use { stream ->
                        stream.send().use { send ->
                            withTimeout(StreamTimeoutMs) {
                                send.writeAll(PlaylistShareProtocol.encodeRequest(request))
                                send.finish()
                            }
                        }
                        stream.recv().use { receive ->
                            val status = withTimeout(StreamTimeoutMs) { receive.readExact(1u).single() }
                            PlaylistShareProtocol.checkStatus(status)
                            consume(receive)
                        }
                    }
                } finally {
                    connection.close(0, byteArrayOf())
                }
            }
        }
    }

    private suspend fun serveRequest(connection: Connection, catalog: PlaylistShareCatalog) {
        withTimeout(StreamTimeoutMs) { connection.acceptBi() }.use { stream ->
            val request = stream.recv().use { receive ->
                withTimeout(StreamTimeoutMs) {
                    PlaylistShareProtocol.decodeRequest(receive.readToEnd(PlaylistShareProtocol.requestLimit))
                }
            }
            stream.send().use { send ->
                when (request) {
                    is PlaylistShareRequest.ListTracks -> sendCatalog(request, catalog, send)
                    is PlaylistShareRequest.ReadArtwork -> sendArtwork(request, catalog, send)
                    is PlaylistShareRequest.ReadTrack -> sendTrack(request, catalog, send)
                }
                withTimeout(StreamTimeoutMs) {
                    send.finish()
                    send.stopped()
                }
            }
        }
    }

    private suspend fun sendArtwork(
        request: PlaylistShareRequest.ReadArtwork,
        catalog: PlaylistShareCatalog,
        send: SendStream,
    ) {
        val bytes = try {
            catalog.artwork(request.shareId, request.trackId)
                ?.takeIf { it.isNotEmpty() && it.size <= PlaylistShareProtocol.ArtworkLimit }
                ?: throw PlaylistShareException(PlaylistShareFailure.TrackUnavailable)
        } catch (error: PlaylistShareException) {
            send.writeTimed(byteArrayOf(error.failure.code))
            return
        }
        send.writeTimed(byteArrayOf(PlaylistShareProtocol.Success))
        send.writeTimed(bytes)
    }

    private suspend fun sendCatalog(
        request: PlaylistShareRequest.ListTracks,
        catalog: PlaylistShareCatalog,
        send: SendStream,
    ) {
        val tracks = try {
            PlaylistShareProtocol.encodePlaylist(catalog.playlist(request.shareId))
        } catch (error: PlaylistShareException) {
            send.writeTimed(byteArrayOf(error.failure.code))
            return
        }
        send.writeTimed(byteArrayOf(PlaylistShareProtocol.Success))
        send.writeTimed(tracks)
    }

    private suspend fun sendTrack(
        request: PlaylistShareRequest.ReadTrack,
        catalog: PlaylistShareCatalog,
        send: SendStream,
    ) {
        val audio = try {
            catalog.openTrack(request.shareId, request.trackId)
        } catch (error: PlaylistShareException) {
            send.writeTimed(byteArrayOf(error.failure.code))
            return
        }
        audio.use {
            if (request.offset < 0 || request.length < PlaylistShareProtocol.UnknownLength ||
                audio.length >= 0 && request.offset > audio.length || !audio.input.skipTo(request.offset)
            ) {
                send.writeTimed(byteArrayOf(PlaylistShareFailure.InvalidRange.code))
                return
            }

            val available = if (audio.length >= 0) audio.length - request.offset else PlaylistShareProtocol.UnknownLength
            val length = when {
                request.length == PlaylistShareProtocol.UnknownLength -> available
                available == PlaylistShareProtocol.UnknownLength -> request.length
                else -> minOf(available, request.length)
            }
            val header = ByteBuffer.allocate(9).put(PlaylistShareProtocol.Success).putLong(length).array()
            send.writeTimed(header)

            val buffer = ByteArray(PlaylistShareProtocol.ChunkSize)
            var remaining = length
            while (remaining != 0L) {
                catalog.checkTrackAccess(request.shareId, request.trackId)
                val limit = if (remaining < 0) buffer.size else minOf(buffer.size.toLong(), remaining).toInt()
                val count = audio.input.read(buffer, 0, limit)
                if (count < 0) {
                    if (remaining > 0) throw EOFException("Audio ended before the requested range")
                    break
                }
                send.writeTimed(if (count == buffer.size) buffer else buffer.copyOf(count))
                if (remaining > 0) remaining -= count
            }
        }
    }

    companion object {
        suspend fun bind(secretKey: ByteArray? = null): IrohPlaylistTransport =
            IrohPlaylistTransport(
                Endpoint.bind(EndpointOptions(secretKey = secretKey, alpns = listOf(PlaylistShareProtocol.alpn))),
            )
    }
}

internal class SharedPlaylistStream(private val receive: RecvStream, val length: Long) {
    private var remaining = length

    suspend fun read(size: Int = PlaylistShareProtocol.ChunkSize): ByteArray {
        require(size > 0)
        if (remaining == 0L) return byteArrayOf()
        val chunk = minOf(size, PlaylistShareProtocol.ChunkSize)
        val limit = if (remaining < 0) chunk else minOf(remaining, chunk.toLong()).toInt()
        val data = withTimeout(StreamTimeoutMs) { receive.read(limit.toUInt()) }
        if (remaining > 0) {
            if (data.isEmpty()) throw EOFException("Incomplete shared audio")
            remaining -= data.size
        }
        return data
    }
}

private suspend fun SendStream.writeTimed(bytes: ByteArray) =
    withTimeout(StreamTimeoutMs) { writeAll(bytes) }

private fun InputStream.skipTo(offset: Long): Boolean {
    var remaining = offset
    while (remaining > 0) {
        val skipped = skip(remaining)
        when {
            skipped > 0 -> remaining -= skipped
            read() < 0 -> return false
            else -> remaining--
        }
    }
    return true
}
