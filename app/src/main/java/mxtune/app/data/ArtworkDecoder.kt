package mxtune.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

internal class ArtworkRequests<K>(parallelism: Int) {
    private class Request(val lock: Mutex = Mutex(), var users: Int = 0)

    private val requests = mutableMapOf<K, Request>()
    private val permits = Semaphore(parallelism)

    suspend fun <T> run(key: K, load: suspend () -> T): T {
        val request = synchronized(requests) {
            requests.getOrPut(key) { Request() }.also { it.users++ }
        }
        try {
            return request.lock.withLock { permits.withPermit { load() } }
        } finally {
            synchronized(requests) {
                if (--request.users == 0) requests.remove(key)
            }
        }
    }
}

internal fun artworkSampleSize(width: Int, height: Int, target: Int): Int {
    require(target > 0)
    val side = maxOf(width, height).toLong()
    var sample = 1
    while (side > target.toLong() * sample && sample < (1 shl 30)) sample *= 2
    return sample
}

internal fun decodeArtwork(bytes: ByteArray, target: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val options = BitmapFactory.Options().apply {
        inSampleSize = artworkSampleSize(bounds.outWidth, bounds.outHeight, target)
    }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

internal fun embeddedArtwork(context: Context, uri: Uri, target: Int): Bitmap? {
    val retriever = MediaMetadataRetriever()
    val picture = try {
        retriever.setDataSource(context, uri)
        retriever.embeddedPicture
    } finally {
        retriever.release()
    }
    return picture?.let { decodeArtwork(it, target) }
}
