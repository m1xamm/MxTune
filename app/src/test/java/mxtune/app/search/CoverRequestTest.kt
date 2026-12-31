package mxtune.app.search

import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverRequestTest {
    @Test
    fun handlesMissingLengthAndRejectsTruncatedOrExcessiveData() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        fun read(length: Long, limit: Long) =
            Buffer().write(bytes).asResponseBody(contentLength = length).use { it.coverBytes(limit) }
        assertArrayEquals(bytes, read(-1, 4))
        assertArrayEquals(bytes, read(4, 4))
        assertNull(read(-1, 3))
        assertNull(read(5, 10))
        assertNull(read(1000, 4))
        assertNull(Buffer().asResponseBody().use { it.coverBytes() })
    }
}
