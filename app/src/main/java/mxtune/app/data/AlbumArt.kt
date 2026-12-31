package mxtune.app.data

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import computer.iroh.IrohAndroid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import mxtune.app.sharing.IrohPlaylistTransport
import mxtune.app.sharing.IrohTrackReference

object AlbumArt {
    private const val TargetSize = 1024
    private const val CacheBytes = 48 * 1024 * 1024
    private val cache =
        object : LruCache<Uri, ImageBitmap>(CacheBytes) {
            override fun sizeOf(key: Uri, value: ImageBitmap): Int = value.asAndroidBitmap().allocationByteCount
        }
    private val missingArtwork = LruCache<Uri, Long>(256)
    private val localRequests = ArtworkRequests<Uri>(3)
    private val remoteRequests = ArtworkRequests<Uri>(3)

    fun peek(uri: Uri): ImageBitmap? = cache.get(uri)

    suspend fun load(context: Context, trackUri: Uri): ImageBitmap? {
        cache.get(trackUri)?.let { return it }
        return withContext(Dispatchers.IO) {
            val remote = IrohTrackReference.fromUri(trackUri)
            val requests = if (remote == null) localRequests else remoteRequests
            requests.run(trackUri) {
                cache.get(trackUri)?.let { return@run it }
                if ((missingArtwork.get(trackUri) ?: 0L) > SystemClock.elapsedRealtime()) return@run null
                val bitmap = try {
                    if (remote == null) embeddedArtwork(context, trackUri, TargetSize)?.asImageBitmap()
                    else loadRemote(context, remote)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    null
                }
                if (bitmap == null) {
                    val ttl = if (remote == null) 15_000L else 60_000L
                    missingArtwork.put(trackUri, SystemClock.elapsedRealtime() + ttl)
                } else {
                    missingArtwork.remove(trackUri)
                    cache.put(trackUri, bitmap)
                }
                bitmap
            }
        }
    }

    private suspend fun loadRemote(context: Context, reference: IrohTrackReference): ImageBitmap? =
        withTimeoutOrNull(8_000) {
            IrohAndroid.installAndroidContext(context.applicationContext)
            val peer = IrohPlaylistTransport.bind()
            try {
                decodeArtwork(peer.artwork(reference.target, reference.trackId), TargetSize)?.asImageBitmap()
            } finally {
                peer.shutdown()
            }
        }
}
