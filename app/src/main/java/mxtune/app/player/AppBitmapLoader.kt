package mxtune.app.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.media3.common.util.BitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import mxtune.app.R
import mxtune.app.data.decodeArtwork
import mxtune.app.data.embeddedArtwork
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future

class AppBitmapLoader(private val context: Context) : BitmapLoader, AutoCloseable {
    private val executor: ListeningExecutorService =
        MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val cache = object : LruCache<Uri, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: Uri, value: Bitmap): Int = value.allocationByteCount
    }
    private val fallback: Bitmap by lazy {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        ContextCompat.getDrawable(context, R.drawable.ic_app_artwork)?.let { drawable ->
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
        }
        bitmap
    }

    override fun supportsMimeType(mimeType: String): Boolean = true

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        executor.submit(Callable { runCatching { decodeArtwork(data, 512) }.getOrNull() ?: fallback })

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        cache.get(uri)?.let { return Futures.immediateFuture(it) }
        return executor.submit(
            Callable {
                cache.get(uri)?.let { return@Callable it }
                val bitmap = runCatching { embeddedArtwork(context, uri, 512) }.getOrNull()
                if (bitmap != null && !executor.isShutdown) cache.put(uri, bitmap)
                bitmap ?: fallback
            },
        )
    }

    override fun close() {
        executor.shutdownNow().forEach { (it as? Future<*>)?.cancel(false) }
        cache.evictAll()
    }
}
