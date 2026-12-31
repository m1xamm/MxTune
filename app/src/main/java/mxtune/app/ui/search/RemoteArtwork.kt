package mxtune.app.ui.search

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mxtune.app.R
import mxtune.app.data.ArtworkRequests
import mxtune.app.data.decodeArtwork
import mxtune.app.search.NewPipeEngine
import mxtune.app.search.requestCover
import mxtune.app.theme.GradientArea
import mxtune.app.theme.LocalThemeColorEffect
import mxtune.app.theme.themeColorEffect
import mxtune.app.theme.themedBackground

private object CoverCache {
    val requests = ArtworkRequests<String>(4)
    private val cache =
        object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
        }

    fun get(url: String): Bitmap? = cache.get(url)

    fun put(url: String, bitmap: Bitmap) {
        cache.put(url, bitmap)
    }
}

private suspend fun loadCover(url: String): Bitmap? =
    withContext(Dispatchers.IO) {
        CoverCache.requests.run(url) {
            CoverCache.get(url)?.let { return@run it }
            for (candidate in NewPipeEngine.highResCoverUrls(url)) {
                val bytes = requestCover(candidate) ?: continue
                val bitmap = runCatching { decodeArtwork(bytes, 1280) }.getOrNull() ?: continue
                CoverCache.put(url, bitmap)
                return@run bitmap
            }
            null
        }
    }

@Composable
fun RemoteArtwork(
    url: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val bitmap by
        produceState(initialValue = url?.let { CoverCache.get(it) }, url) {
            if (url == null) {
                value = null
                return@produceState
            }
            val cached = CoverCache.get(url)
            if (cached != null) {
                value = cached
                return@produceState
            }
            value = null
            value = loadCover(url)
        }
    if (bitmap != null) {
        val image: ImageBitmap = bitmap!!.asImageBitmap()
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.themeColorEffect(LocalThemeColorEffect.current, inverse = true),
        )
    } else {
        Box(
            modifier =
                modifier.themedBackground(
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    GradientArea.Surfaces,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                tint = iconTint,
            )
        }
    }
}
