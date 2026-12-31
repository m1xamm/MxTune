package mxtune.app.update

import android.content.Context
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import mxtune.app.BuildConfig
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

internal data class ReleaseApk(val version: String, val url: String, val size: Long, val digest: String?)

internal sealed interface UpdateCheck {
    data object NoRelease : UpdateCheck
    data class Current(val notes: String) : UpdateCheck
    data object MissingApk : UpdateCheck
    data class Available(val apk: ReleaseApk, val notes: String) : UpdateCheck
}

private const val Repository = "m1xamm/MxTune"
private val stableTag = Regex("""[vV]?(\d+)\.(\d+)\.(\d+)""")

private fun versionParts(tag: String): List<Int> {
    val match = stableTag.matchEntire(tag) ?: throw IOException()
    return match.groupValues.drop(1).map { it.toIntOrNull() ?: throw IOException() }
}

internal fun isNewerRelease(tag: String, installed: String): Boolean {
    val release = versionParts(tag)
    val current = versionParts(installed)
    val changed = release.indices.firstOrNull { release[it] != current[it] } ?: return false
    return release[changed] > current[changed]
}

internal fun selectApk(tag: String, assets: List<ReleaseApk>): ReleaseApk? {
    val candidates = assets.filter { asset ->
        val url = asset.url.toHttpUrlOrNull() ?: return@filter false
        val path = url.pathSegments
        asset.size > 0 && url.isHttps && url.host == "github.com" && url.port == 443 &&
            path.size == 6 && path.take(5).joinToString("/") == "$Repository/releases/download/$tag" &&
            path.last().endsWith(".apk", ignoreCase = true)
    }
    return candidates.singleOrNull() ?: candidates.singleOrNull {
        it.url.substringAfterLast('/').contains("universal", ignoreCase = true)
    }
}

internal suspend fun checkForUpdate(): UpdateCheck =
    request("https://api.github.com/repos/$Repository/releases/latest") { response ->
        if (response.code == 404) return@request UpdateCheck.NoRelease
        if (!response.isSuccessful) throw IOException()
        val release = JSONObject(response.body?.string() ?: throw IOException())
        if (release.getBoolean("draft") || release.getBoolean("prerelease")) return@request UpdateCheck.NoRelease
        val tag = release.getString("tag_name")
        val version = tag.removePrefix("v").removePrefix("V")
        val notes = if (release.isNull("body")) "" else release.getString("body").trim()
        if (!isNewerRelease(tag, BuildConfig.VERSION_NAME)) {
            return@request UpdateCheck.Current(if (versionParts(tag) == versionParts(BuildConfig.VERSION_NAME)) notes else "")
        }
        val files = release.getJSONArray("assets")
        val assets = buildList {
            for (index in 0 until files.length()) {
                val file = files.getJSONObject(index)
                if (file.optString("state") != "uploaded") continue
                add(
                    ReleaseApk(
                        version, file.getString("browser_download_url"), file.getLong("size"),
                        if (file.isNull("digest")) null else file.getString("digest"),
                    ),
                )
            }
        }
        val apk = selectApk(tag, assets) ?: return@request UpdateCheck.MissingApk
        UpdateCheck.Available(apk, notes)
    }

private val client by lazy {
    OkHttpClient.Builder()
        .followSslRedirects(false)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
}

private suspend fun <T> request(url: String, read: (Response) -> T): T =
    suspendCancellableCoroutine { continuation ->
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MxTune/${BuildConfig.VERSION_NAME}")
            .build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                continuation.resumeWith(runCatching { response.use(read) })
            }
        })
    }

internal suspend fun downloadUpdate(context: Context, apk: ReleaseApk, progress: (Int) -> Unit): File =
    request(apk.url) { response ->
        if (!response.isSuccessful) throw IOException()
        val body = response.body ?: throw IOException()
        val folder = File(context.cacheDir, "updates").apply { mkdirs() }
        val temporary = File.createTempFile("mxtune-", ".apk", folder)
        try {
            val hash = MessageDigest.getInstance("SHA-256")
            var received = 0L
            var percent = 0
            val input = body.byteStream()
            temporary.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    received += count
                    if (received > apk.size) throw InvalidUpdate()
                    output.write(buffer, 0, count)
                    hash.update(buffer, 0, count)
                    val next = (100L * received / apk.size).toInt()
                    if (next != percent) {
                        percent = next
                        progress(percent)
                    }
                }
            }
            if (received != apk.size) throw InvalidUpdate()
            if (apk.digest != null && !apk.digest.equals("sha256:" + hash.digest().toHexString(), ignoreCase = true)) {
                throw InvalidUpdate()
            }
            verifyUpdate(context, temporary, apk.version)
            val verified = File(folder, "MxTune.apk")
            if (!temporary.renameTo(verified)) throw IOException()
            verified
        } finally {
            temporary.delete()
        }
    }
