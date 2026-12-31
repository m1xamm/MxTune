package mxtune.app.sharing

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import computer.iroh.IrohAndroid
import java.io.IOException
import java.io.InterruptedIOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

internal data class IrohTrackReference(val target: PlaylistShareTarget, val trackId: Long) {
    fun toUri(): Uri = Uri.Builder()
        .scheme(Scheme)
        .authority(target.endpointId)
        .appendPath(target.shareId.toString())
        .appendPath(trackId.toString())
        .build()

    companion object {
        const val Scheme = "mxtune-iroh"
        const val LocalTrackQuery = "localTrack"

        fun fromUri(uri: Uri?): IrohTrackReference? {
            if (uri?.scheme != Scheme || uri.pathSegments.size != 2) return null
            val endpoint = uri.host ?: return null
            val share = runCatching { UUID.fromString(uri.pathSegments[0]) }.getOrNull() ?: return null
            val track = uri.pathSegments[1].toLongOrNull() ?: return null
            return IrohTrackReference(PlaylistShareTarget(endpoint, share), track)
        }
    }
}

@UnstableApi
internal class PlaylistAudioDataSource(context: Context) : DataSource {
    private val local = DefaultDataSource.Factory(context).createDataSource()
    private val remote = IrohTrackDataSource(context.applicationContext)
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        local.addTransferListener(transferListener)
        remote.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        if (dataSpec.uri.scheme != IrohTrackReference.Scheme) {
            active = local
            return local.open(dataSpec)
        }
        val localId = dataSpec.uri.getQueryParameter(IrohTrackReference.LocalTrackQuery)?.toLongOrNull()
        if (localId != null && localId > 0L) {
            active = local
            val localUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, localId)
            try {
                return local.open(dataSpec.withUri(localUri))
            } catch (error: Exception) {
                if (error !is IOException && error !is SecurityException || dataSpec.position != 0L) throw error
                local.close()
            }
        }
        active = remote
        return remote.open(dataSpec)
    }

    override fun getUri(): Uri? = active?.uri

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        checkNotNull(active).read(buffer, offset, length)

    override fun close() {
        val source = active
        active = null
        source?.close()
    }
}

@UnstableApi
internal class IrohTrackReadException(cause: Exception, reason: Int) : DataSourceException(cause, reason)

@UnstableApi
private class IrohTrackDataSource(private val context: Context) : BaseDataSource(true) {
    private var uri: Uri? = null
    private var transfer: Transfer? = null
    private var currentChunk = ByteArray(0)
    private var chunkOffset = 0

    override fun open(dataSpec: DataSpec): Long {
        val reference = IrohTrackReference.fromUri(dataSpec.uri)
            ?: throw IrohTrackReadException(IllegalArgumentException(), PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        transferInitializing(dataSpec)
        val pending = Transfer()
        transfer = pending
        pending.job = CoroutineScope(Dispatchers.IO).launch {
            try {
                IrohAndroid.installAndroidContext(context)
                val peer = IrohPlaylistTransport.bind()
                try {
                    peer.readTrack(reference.target, reference.trackId, dataSpec.position, dataSpec.length) { stream ->
                        pending.size.complete(stream.length)
                        while (true) {
                            val bytes = stream.read()
                            if (bytes.isEmpty()) break
                            pending.chunks.send(bytes)
                        }
                    }
                    pending.chunks.close()
                } finally {
                    peer.shutdown()
                }
            } catch (error: Exception) {
                val failure = when (error) {
                    is TimeoutCancellationException -> IrohTrackReadException(error, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT)
                    is CancellationException -> error
                    is PlaylistShareException -> IrohTrackReadException(error, when (error.failure) {
                        PlaylistShareFailure.Closed -> PlaybackException.ERROR_CODE_IO_NO_PERMISSION
                        PlaylistShareFailure.TrackUnavailable -> PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
                        PlaylistShareFailure.InvalidRange -> PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE
                        PlaylistShareFailure.CatalogTooLarge -> PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                    })
                    else -> IrohTrackReadException(error, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
                }
                pending.size.completeExceptionally(failure)
                pending.chunks.close(failure)
            }
        }
        try {
            val size = waitForTransfer { pending.size.await() }
            uri = dataSpec.uri
            transferStarted(dataSpec)
            return size
        } catch (error: Exception) {
            close()
            throw error
        }
    }

    override fun getUri(): Uri? = uri

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val pending = checkNotNull(transfer)
        if (chunkOffset == currentChunk.size) {
            val result = waitForTransfer { pending.chunks.receiveCatching() }
            result.exceptionOrNull()?.let { throw it }
            val chunk = result.getOrNull() ?: return C.RESULT_END_OF_INPUT
            currentChunk = chunk
            chunkOffset = 0
        }
        val count = minOf(length, currentChunk.size - chunkOffset)
        currentChunk.copyInto(buffer, offset, chunkOffset, chunkOffset + count)
        chunkOffset += count
        bytesTransferred(count)
        return count
    }

    override fun close() {
        transfer?.let {
            it.job?.cancel()
            it.chunks.cancel()
        }
        transfer = null
        currentChunk = ByteArray(0)
        chunkOffset = 0
        if (uri != null) {
            uri = null
            transferEnded()
        }
    }

    private fun <T> waitForTransfer(block: suspend () -> T): T =
        try {
            runBlocking { block() }
        } catch (error: InterruptedException) {
            throw InterruptedIOException().apply { initCause(error) }
        } catch (error: CancellationException) {
            throw InterruptedIOException().apply { initCause(error) }
        }

    private class Transfer {
        val size = CompletableDeferred<Long>()
        val chunks = Channel<ByteArray>(capacity = 1)
        var job: Job? = null
    }
}
