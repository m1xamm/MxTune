package mxtune.app.search

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPartsTest {
    @Test
    fun wholeResponseRejectsUnexpectedPartialDataAndChangedLengths() {
        assertEquals(20L, wholeResponseLength(200, null, -1, 20))
        assertEquals(20L, wholeResponseLength(206, "bytes 0-19/20", 20))
        assertNull(wholeResponseLength(200, null, -1))
        assertThrows(IOException::class.java) { wholeResponseLength(200, null, 19, 20) }
        assertThrows(IOException::class.java) { wholeResponseLength(200, "bytes 0-9/20", 10) }
        assertThrows(IOException::class.java) { wholeResponseLength(206, "bytes 0-9/20", 10) }
        assertThrows(IOException::class.java) { wholeResponseLength(206, "bytes 10-19/20", 10) }
        assertThrows(IOException::class.java) { wholeResponseLength(206, null, -1) }
        assertThrows(IOException::class.java) { wholeResponseLength(204, null, 0) }
    }

    @Test
    fun copyingChecksBoundsBeforeWritingAndRejectsShortResponses() {
        val bytes = ByteArray(300_000) { it.toByte() }
        val sink = ByteArrayOutputStream()
        runBlocking { bytes.inputStream().copyDownload(null, null, sink::write) }
        assertArrayEquals(bytes, sink.toByteArray())
        sink.reset()
        assertThrows(IOException::class.java) {
            runBlocking { bytes.inputStream().copyDownload(1L, null, sink::write) }
        }
        assertEquals(0, sink.size())
        assertThrows(IOException::class.java) {
            runBlocking { bytes.inputStream().copyDownload(bytes.size + 1L, null, sink::write) }
        }
        assertThrows(IOException::class.java) {
            runBlocking { byteArrayOf().inputStream().copyDownload(null, null, sink::write) }
        }
    }

    @Test
    fun cancellingCopyStopsAfterCurrentWrite() = runBlocking {
        var writes = 0
        val transfer = launch {
            ByteArray(500_000).inputStream().copyDownload(null, null) { _, _, _ ->
                writes++
                cancel()
            }
        }
        transfer.join()
        assertTrue(transfer.isCancelled)
        assertEquals(1, writes)
    }

    @Test
    fun concurrentProgressIsOrderedAndPublishedOncePerPercent() = runBlocking {
        val reports = mutableListOf<Float>()
        val progress = DownloadProgress(20_000L) { reports.add(it) }
        downloadParts(20_000, 6) { progress.advance(1) }
        assertEquals((0..100).map { it / 100f }, reports)
        assertThrows(IOException::class.java) { progress.advance(1) }
        val large = DownloadProgress(Long.MAX_VALUE) { reports.add(it) }
        large.advance(Long.MAX_VALUE - 1)
        large.advance(1)
        assertEquals(listOf(0.99f, 1f), reports.takeLast(2))
    }

    @Test
    fun rangeUsesExactStartEndAndTotal() {
        val range = DownloadRange.hls("500@10", 0)
        assertEquals("bytes=10-509", range.header)
        assertEquals(500L, range.size)
        assertEquals(620L, range.responseTotal("bytes 10-509/620"))
        assertEquals(DownloadRange(510, 514), DownloadRange.hls("5", range.end + 1))
        for (header in listOf(null, "bytes 9-508/620", "bytes 10-509/509", "bytes 10-510/620", "bytes */620")) {
            assertNull(range.responseTotal(header))
        }
    }

    @Test
    fun rejectsOverflowAndMalformedOffsets() {
        for (spec in listOf("", "0", "-1", "1@-1", "20@", "3@4@5", "5@${Long.MAX_VALUE}")) {
            assertThrows(IOException::class.java) { DownloadRange.hls(spec, 0) }
        }
    }

    @Test
    fun eachPartIsAssignedOnce() = runBlocking {
        val calls = AtomicIntegerArray(2000)
        downloadParts(calls.length(), 3) { calls.incrementAndGet(it) }
        assertTrue((0 until calls.length()).all { calls.get(it) == 1 })
    }

    @Test(timeout = 5000)
    fun failureWaitsForOtherWritersBeforeReturning() {
        val writers = AtomicInteger()
        val started = CountDownLatch(2)
        assertThrows(IOException::class.java) {
            runBlocking {
                downloadParts(50, 2) { part ->
                    writers.incrementAndGet()
                    try {
                        started.countDown()
                        assertTrue(started.await(2, TimeUnit.SECONDS))
                        if (part == 0) throw IOException("Incomplete part")
                    } finally {
                        writers.decrementAndGet()
                    }
                }
            }
        }
        assertEquals(0, writers.get())
    }
}
