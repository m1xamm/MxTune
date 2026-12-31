package mxtune.app.search

import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody

internal fun ResponseBody.coverBytes(limit: Long = 8L * 1024 * 1024): ByteArray? {
    val length = contentLength()
    if (length == 0L || length > limit) return null
    val data = source()
    if (data.request(limit + 1)) return null
    return data.readByteArray().takeIf { it.isNotEmpty() && (length < 0 || it.size.toLong() == length) }
}

internal suspend fun requestCover(url: String): ByteArray? {
    val request = try {
        Request.Builder().url(url).header("User-Agent", NewPipeEngine.UserAgent).build()
    } catch (_: IllegalArgumentException) {
        return null
    }
    return suspendCancellableCoroutine { continuation ->
        val call = NewPipeEngine.client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resume(null)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = try {
                    response.use { if (it.isSuccessful) it.body?.coverBytes() else null }
                } catch (_: IOException) {
                    null
                }
                continuation.resume(result)
            }
        })
    }
}
