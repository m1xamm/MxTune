package mxtune.app.update

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdatesTest {
    private val tag = "v1.0.1"
    private val base = "https://github.com/m1xamm/MxTune/releases/download/$tag"

    private fun asset(filename: String) = ReleaseApk("1.0.1", "$base/$filename", 1024L, null)

    @Test
    fun comparesStableTagsNumerically() {
        assertTrue(isNewerRelease("v1.0.1", "1.0.0"))
        assertTrue(isNewerRelease("1.10.0", "1.9.9"))
        assertTrue(isNewerRelease("v2.0.0", "1.12.10"))
        assertFalse(isNewerRelease("v1.0.0", "1.0.0"))
        assertFalse(isNewerRelease("1.9.11", "1.10.0"))
    }

    @Test
    fun rejectsInvalidOrPreviewTags() {
        listOf("v1.0", "1.0.2-beta.1", "nightly", "v1.0.1/extra", "1.0.99999999999").forEach {
            assertThrows(IOException::class.java) { isNewerRelease(it, "1.0.0") }
        }
    }

    @Test
    fun acceptsOneApkRegardlessOfOtherFiles() {
        val apk = asset("MxTune-1.0.1.apk")
        assertEquals(apk, selectApk(tag, listOf(asset("source.zip"), apk, asset("MxTune.apk.sha256"))))
        assertNull(selectApk(tag, listOf(asset("MxTune.aab"))))
        assertNull(selectApk(tag, listOf(apk.copy(size = 0))))
    }

    @Test
    fun choosesUniversalAndRejectsAmbiguousDownloads() {
        val split = listOf(asset("arm64.apk"), asset("x86.apk"))
        val apk = asset("MxTune-universal.apk")
        assertNull(selectApk(tag, split))
        assertEquals(apk, selectApk(tag, split + apk))
        assertNull(selectApk(tag, split + apk + asset("other-universal.apk")))
    }

    @Test
    fun rejectsForeignRepositoriesTagsAndOrigins() {
        val apk = asset("app.apk")
        listOf(
            base.replace("https:", "http:"),
            base.replace("github.com", "github.com.example.org"),
            base.replace("m1xamm", "another"),
            base.replace("MxTune", "MxTuneFork"),
            base.replace(tag, "v1.0.0"),
        ).forEach {
            assertNull(selectApk(tag, listOf(apk.copy(url = "$it/app.apk"))))
        }
    }
}
