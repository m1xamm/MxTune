package mxtune.app.search

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AudioSourceCacheTest {
    private val audio = AudioSource("test", "m4a", "audio/mp4")

    @Test
    fun readsDoNotExtendLifetime() {
        var time = Long.MAX_VALUE - 10
        val cache = AudioSourceCache { time }
        cache["a"] = audio
        time += TimeUnit.MINUTES.toNanos(30) - 1
        assertSame(audio, cache["a"])
        time++
        assertNull(cache["a"])
    }

    @Test
    fun evictsLeastRecentlyUsedAndHonorsInvalidation() {
        val cache = AudioSourceCache(2)
        cache["a"] = audio
        cache["b"] = audio
        assertSame(audio, cache["a"])
        cache["c"] = audio
        assertNull(cache["b"])
        assertSame(audio, cache["a"])
        cache.remove("a")
        assertNull(cache["a"])
        assertSame(audio, cache["c"])
        cache.clear()
        assertNull(cache["c"])
    }
}
