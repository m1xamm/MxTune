package mxtune.app.search

import java.io.RandomAccessFile
import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Mp4TaggerTest {
    @get:Rule val files = TemporaryFolder()

    private fun box(type: String, payload: ByteArray, extended: Boolean = false): ByteArray {
        val total = payload.size + if (extended) 16 else 8
        return ByteBuffer.allocate(total).apply {
            putInt(if (extended) 1 else total)
            put(type.toByteArray(Charsets.ISO_8859_1))
            if (extended) putLong(total.toLong())
            put(payload)
        }.array()
    }

    private fun tag(bytes: ByteArray): ByteArray? {
        val input = files.newFile().apply { writeBytes(bytes) }
        val output = files.newFile()
        val tagged = Mp4Tagger.writeTagged(input, output, "title", "artist", null)
        assertArrayEquals(bytes, input.readBytes())
        return if (tagged) output.readBytes() else null
    }

    private fun verifyOffsets(extended: Boolean, replace: Boolean) {
        val before = box("mdat", byteArrayOf(1, 2, 3))
        val after = box("mdat", byteArrayOf(4, 5, 6))
        val opaque = box("©abc", byteArrayOf(7, 8, 9))
        val metadata = if (replace) box("udta", box("free", ByteArray(500))) else byteArrayOf()
        fun movie(offset: Int): ByteArray {
            val short = ByteBuffer.allocate(16).putInt(0).putInt(2).putInt(8).putInt(offset).array()
            val wide = ByteBuffer.allocate(24).putInt(0).putInt(2).putLong(8).putLong(offset.toLong()).array()
            val table = box("stbl", box("stco", short) + box("co64", wide), extended)
            return box("moov", opaque + box("trak", box("mdia", box("minf", table))) + metadata, extended)
        }
        val oldOffset = before.size + movie(0).size + 8
        val tagged = requireNotNull(tag(before + movie(oldOffset) + after))
        val newOffset = tagged.size - after.size + 8
        assertTrue(if (replace) newOffset < oldOffset else newOffset > oldOffset)
        assertArrayEquals(before, tagged.copyOf(before.size))
        assertArrayEquals(after, tagged.takeLast(after.size).toByteArray())
        val buffer = ByteBuffer.wrap(tagged)
        val size = tagged.size - before.size - after.size
        assertEquals(if (extended) 1 else size, buffer.getInt(before.size))
        if (extended) assertEquals(size.toLong(), buffer.getLong(before.size + 8))
        val text = tagged.toString(Charsets.ISO_8859_1)
        val start = text.indexOf("©abc") - 4
        assertArrayEquals(opaque, tagged.copyOfRange(start, start + opaque.size))
        assertTrue(text.contains("title") && text.contains("artist"))
        val short = text.indexOf("stco") + 12
        val wide = text.indexOf("co64") + 12
        assertEquals(8, buffer.getInt(short))
        assertEquals(newOffset, buffer.getInt(short + 4))
        assertEquals(8L, buffer.getLong(wide))
        assertEquals(newOffset.toLong(), buffer.getLong(wide + 8))
    }

    @Test
    fun normalMovieKeepsOpaqueBoxesAndShiftsLaterMediaOnly() = verifyOffsets(false, false)

    @Test
    fun extendedHeadersSurviveMetadataShrink() = verifyOffsets(true, true)

    @Test
    fun terminalZeroSizedChildDoesNotSwallowNewMetadata() {
        val child = box("free", byteArrayOf(1, 2)).apply { fill(0, 0, 4) }
        val tagged = requireNotNull(tag(box("moov", child)))
        assertEquals(child.size, ByteBuffer.wrap(tagged).getInt(8))
        assertEquals(8 + child.size + 4, tagged.toString(Charsets.ISO_8859_1).indexOf("udta"))
    }

    @Test
    fun malformedOrTruncatedBoxesRejectTagging() {
        val valid = box("free", byteArrayOf(1))
        val invalid = listOf(
            valid.copyOf(3),
            valid.copyOf(8),
            box("free", byteArrayOf(), true).copyOf(12),
            box("free", byteArrayOf(), true).apply { ByteBuffer.wrap(this).putLong(8, Long.MAX_VALUE) },
            valid.copyOf().apply { ByteBuffer.wrap(this).putInt(0, 7) },
        )
        for (bad in invalid) {
            assertTrue(tag(box("moov", valid) + bad) == null)
            assertTrue(tag(box("moov", valid + bad)) == null)
            assertTrue(tag(box("moov", box("trak", valid + bad))) == null)
        }
        assertTrue(tag(box("moov", valid) + box("moov", valid)) == null)
    }

    @Test
    fun invalidOffsetTablesRejectTagging() {
        val invalid = listOf(
            box("stco", ByteArray(7)),
            box("stco", ByteBuffer.allocate(8).putInt(0).putInt(Int.MAX_VALUE).array()),
            box("stco", ByteBuffer.allocate(12).putInt(0).putInt(1).putInt(8).array()),
            box("co64", ByteBuffer.allocate(16).putInt(0).putInt(1).putLong(Long.MAX_VALUE).array()),
        )
        for (table in invalid) assertTrue(tag(box("moov", box("stbl", table))) == null)
    }

    @Test
    fun excessDepthAndOversizedMovieAreRejected() {
        var deep = box("free", byteArrayOf())
        repeat(32) { deep = box("trak", deep) }
        assertTrue(tag(box("moov", deep)) == null)
        val input = files.newFile()
        RandomAccessFile(input, "rw").use {
            it.writeInt(0)
            it.writeBytes("moov")
            it.setLength(17L * 1024 * 1024)
        }
        assertFalse(Mp4Tagger.writeTagged(input, files.newFile(), "title", "artist", null))
    }

    @Test
    fun coverAndUtf8TagsHaveExactBoxSizes() {
        val movie = box("moov", box("free", byteArrayOf()))
        val image = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x10)
        val cover = files.newFile().apply { writeBytes(image) }
        val input = files.newFile().apply { writeBytes(movie) }
        val output = files.newFile()
        assertTrue(Mp4Tagger.writeTagged(input, output, "Тест", "", cover))
        fun item(name: String, format: Int, bytes: ByteArray) =
            box(name, box("data", ByteBuffer.allocate(8).putInt(format).putInt(0).array() + bytes))
        val items = item("©nam", 1, "Тест".encodeToByteArray()) + item("covr", 14, image)
        val handler = ByteArray(25).apply { "mdir".encodeToByteArray().copyInto(this, 8) }
        val meta = box("meta", ByteArray(4) + box("hdlr", handler) + box("ilst", items))
        assertArrayEquals(box("moov", box("free", byteArrayOf()) + box("udta", meta)), output.readBytes())
        assertTrue(tag(movie + box("moof", byteArrayOf())) == null)
    }

    @Test
    fun sameFileCannotBeTruncated() {
        val bytes = box("moov", box("free", byteArrayOf()))
        val input = files.newFile().apply { writeBytes(bytes) }
        assertFalse(Mp4Tagger.writeTagged(input, input, "title", "artist", null))
        assertArrayEquals(bytes, input.readBytes())
    }
}
