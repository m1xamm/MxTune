package mxtune.app.data

import java.io.ByteArrayOutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTest {

    @Test
    fun lrcParsesTimestampsOffsetAndMultiTags() {
        val raw =
            """
            [ar:Test]
            [offset:+100]
            [00:01.50]First line
            [00:03.25][00:10.00]Chorus line
            [00:05]Fifth
            """.trimIndent()
        val lines = LrcParser.parse(raw)
        assertEquals(listOf(1400L, 3150L, 4900L, 9900L), lines.map { it.timeMs })
        assertEquals(
            listOf("First line", "Chorus line", "Fifth", "Chorus line"),
            lines.map { it.text },
        )
    }

    @Test
    fun lrcReturnsEmptyForPlainText() {
        assertEquals(emptyList<LyricLine>(), LrcParser.parse("just\nplain\ntext"))
    }

    @Test
    fun lrcFormatRoundTrips() {
        val lines = listOf(LyricLine(1234L, "a"), LyricLine(65439L, "b"))
        assertEquals(lines, LrcParser.parse(LrcParser.format(lines)))
    }

    @Test
    fun activeLineHandlesSeeksAndIdenticalTimes() {
        val lines = List(5000) { LyricLine(it / 3 * 100L, "line") }
        assertEquals(-1, activeLyricIndex(emptyList(), 0L))
        assertEquals(2, activeLyricIndex(lines, 0L))
        val random = kotlin.random.Random(42)
        val positions = listOf(Long.MAX_VALUE, -1L, 0L, 100L, 99L) +
            List(2000) { random.nextLong(-1000L, 200000L) }
        for (position in positions) {
            assertEquals(lines.indexOfLast { it.timeMs <= position }, activeLyricIndex(lines, position))
        }
    }

    @Test
    fun activeLineSearchHasLogarithmicReadBound() {
        var reads = 0
        val lines = object : AbstractList<LyricLine>() {
            override val size = 100000
            override fun get(index: Int): LyricLine {
                reads++
                return LyricLine(index * 100L, "line")
            }
        }
        assertEquals(2, activeLyricIndex(lines, 200L))
        assertEquals(true, reads <= 17)
    }

    @Test
    fun betweenUpdatesUsesActualPlaybackSpeed() {
        assertEquals(1025L, interpolatedLyricPosition(1000, 100000000, 0.25f))
        assertEquals(1300L, interpolatedLyricPosition(1000, 100000000, 3f))
        assertEquals(1000L, interpolatedLyricPosition(1000, -1, 1f))
    }

    @Test
    fun lyricTokensSplitWordsAndCjkCharacters() {
        val text = "Hello, world! 引き抜く"
        val tokens = lyricTokenRanges(text).map { text.substring(it) }
        assertEquals(listOf("Hello,", "world!", "引", "き", "抜", "く"), tokens)
    }

    @Test
    fun lyricWordStartsFitBeforeNextLine() {
        val starts = lyricWordStarts(1000L, 3000L, 5)
        assertEquals(5, starts.size)
        assertEquals(1000L, starts.first())
        assertEquals(true, starts.all { it < 3000L - LyricWordFadeMs })
        assertEquals(true, starts.zipWithNext().all { (a, b) -> a <= b })
        val capped = lyricWordStarts(0L, 60_000L, 4)
        assertEquals(true, capped.all { it <= 4 * LyricWordStepMs })
    }

    @Test
    fun readsId3UsltUtf8() {
        val payload = byteArrayOf(3) + "eng".toByteArray() + byteArrayOf(0) + "Hello\nWorld".toByteArray()
        assertEquals("Hello\nWorld", readTemp(id3v23("USLT" to payload)))
    }

    @Test
    fun readsId3UsltUtf16() {
        val payload =
            byteArrayOf(1) +
                "eng".toByteArray() +
                byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0, 0) +
                "Привет".toByteArray(Charsets.UTF_16LE)
        assertEquals("Привет", readTemp(id3v23("USLT" to payload)))
    }

    @Test
    fun readsFlacVorbisComment() {
        val bytes = flacWithComment(listOf("ARTIST=Someone", "LYRICS=[00:01.00]Line"))
        assertEquals("[00:01.00]Line", readTemp(bytes))
    }

    @Test
    fun readsMp4LyricsAtom() {
        val data = atom("data", ByteArray(8) + "Hello mp4".toByteArray())
        val lyric = atom("\u00A9lyr", data)
        val ilst = atom("ilst", lyric)
        val meta = atom("meta", ByteArray(4) + ilst)
        val udta = atom("udta", meta)
        val moov = atom("moov", udta)
        val ftyp = atom("ftyp", "M4A ".toByteArray() + ByteArray(8))
        assertEquals("Hello mp4", readTemp(ftyp + moov))
    }

    @Test
    fun returnsNullWhenNoLyrics() {
        assertNull(readTemp("fLaC".toByteArray() + byteArrayOf(0x84.toByte(), 0, 0, 0)))
    }

    @Test
    fun rejectsOverflowInId3FrameAndExtendedHeader() {
        val tag = id3v23("USLT" to ByteArray(12))
        be32(Int.MAX_VALUE).copyInto(tag, 14)
        assertNull(readTemp(tag))
        tag[5] = 0x40
        be32(Int.MAX_VALUE).copyInto(tag, 10)
        assertNull(readTemp(tag))
        be32(-10).copyInto(tag, 10)
        assertNull(readTemp(tag))
    }

    @Test
    fun invalidVorbisLengthsDoNotReadOutsideBlock() {
        val huge = be32(Int.MAX_VALUE).reversedArray()
        assertNull(EmbeddedLyrics.parseVorbisComment(huge + ByteArray(4)))
        assertNull(EmbeddedLyrics.parseVorbisComment(ByteArray(4) + byteArrayOf(1, 0, 0, 0) + huge))
        val block = flacWithComment(listOf("UNSYNCEDLYRICS=valid", "x"))
        huge.copyInto(block, block.size - 5)
        assertEquals("valid", readTemp(block))
    }

    private fun readTemp(bytes: ByteArray): String? {
        val file = Files.createTempFile("mxlyrics", ".bin").toFile()
        try {
            file.writeBytes(bytes)
            return RandomAccessFile(file, "r").use { raf -> EmbeddedLyrics.read(raf.channel) }
        } finally {
            file.delete()
        }
    }

    private fun be32(value: Int): ByteArray =
        byteArrayOf(
            (value ushr 24).toByte(),
            (value ushr 16).toByte(),
            (value ushr 8).toByte(),
            value.toByte(),
        )

    private fun id3v23(vararg frames: Pair<String, ByteArray>): ByteArray {
        val body = ByteArrayOutputStream()
        frames.forEach { (id, payload) ->
            body.write(id.toByteArray(Charsets.ISO_8859_1))
            body.write(be32(payload.size))
            body.write(byteArrayOf(0, 0))
            body.write(payload)
        }
        val content = body.toByteArray()
        val size = content.size
        val header =
            byteArrayOf(
                'I'.code.toByte(),
                'D'.code.toByte(),
                '3'.code.toByte(),
                3,
                0,
                0,
                ((size ushr 21) and 0x7F).toByte(),
                ((size ushr 14) and 0x7F).toByte(),
                ((size ushr 7) and 0x7F).toByte(),
                (size and 0x7F).toByte(),
            )
        return header + content
    }

    private fun flacWithComment(entries: List<String>): ByteArray {
        val comment = ByteArrayOutputStream()
        fun le32(value: Int) {
            comment.write(
                byteArrayOf(
                    value.toByte(),
                    (value ushr 8).toByte(),
                    (value ushr 16).toByte(),
                    (value ushr 24).toByte(),
                ),
            )
        }
        val vendor = "test".toByteArray()
        le32(vendor.size)
        comment.write(vendor)
        le32(entries.size)
        entries.forEach { entry ->
            val bytes = entry.toByteArray(Charsets.UTF_8)
            le32(bytes.size)
            comment.write(bytes)
        }
        val block = comment.toByteArray()
        val header =
            byteArrayOf(
                (0x80 or 4).toByte(),
                ((block.size ushr 16) and 0xFF).toByte(),
                ((block.size ushr 8) and 0xFF).toByte(),
                (block.size and 0xFF).toByte(),
            )
        return "fLaC".toByteArray() + header + block
    }

    private fun atom(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(be32(8 + payload.size))
        out.write(type.toByteArray(Charsets.ISO_8859_1))
        out.write(payload)
        return out.toByteArray()
    }
}
