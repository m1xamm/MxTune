package mxtune.app.search

import android.content.Context
import org.json.JSONObject

class SearchPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("search", Context.MODE_PRIVATE)

    fun targetPlaylist(): String? = prefs.getString(KEY_TARGET, null)

    fun saveTargetPlaylist(name: String?) {
        prefs.edit().apply {
            if (name == null) remove(KEY_TARGET) else putString(KEY_TARGET, name)
        }.apply()
    }

    fun downloaded(): Map<String, Long> {
        val raw = prefs.getString(KEY_DOWNLOADED, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            buildMap {
                val keys = json.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, json.optLong(key, -1L))
                }
            }.filterValues { it > 0L }
        }.getOrDefault(emptyMap())
    }

    fun saveDownloaded(entries: Map<String, Long>) {
        val json = JSONObject()
        entries.forEach { (key, id) -> json.put(key, id) }
        prefs.edit().putString(KEY_DOWNLOADED, json.toString()).apply()
    }

    private companion object {
        const val KEY_TARGET = "target_playlist"
        const val KEY_DOWNLOADED = "downloaded_tracks"
    }
}
