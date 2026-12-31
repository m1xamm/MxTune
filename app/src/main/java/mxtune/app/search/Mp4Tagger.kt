package mxtune.app.search

import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.file.Files

object Mp4Tagger {
    private const val BoxHeader = 8
    private const val MaxMovieBytes = 16L * 1024 * 1024
    private const val MaxCoverBytes = 8L * 1024 * 1024
    private const val MaxBoxes = 32_768
    private const val Utf8DataType = 1
    private const val JpegDataType = 13
    private const val PngDataType = 14

    private val containers = setOf("trak", "mdia", "minf", "stbl", "edts", "dinf", "udta")

    private data class TopBox(
        val offset: Long,
        val headerSize: Int,
        val size: Long,
    )

    private data class BoxSpan(
        val offset: Int,
        val size: Int,
        val headerSize: Int,
        val type: String,
    )

    fun writeTagged(
        input: File,
        output: File,
        title: String,
        artist: String,
        cover: File?,
    ): Boolean {
        return try {
            if (output.exists() && Files.isSameFile(input.toPath(), output.toPath())) return false
            RandomAccessFile(input, "r").use { raf ->
                val movie = readMovieBox(raf) ?: return false
                val payloadSize = movie.size - movie.headerSize
                if (payloadSize !in 1L..MaxMovieBytes) return false
                val payload = ByteArray(payloadSize.toInt())
                raf.seek(movie.offset + movie.headerSize)
                raf.readFully(payload)
                val children = parseChildren(payload, 0, payload.size)
                val oldUdtaSize = children.filter { it.type == "udta" }.sumOf { it.size }
                val coverBytes = runCatching { cover?.takeIf { it.length() in 1L..MaxCoverBytes }?.readBytes() }.getOrNull()
                val udta = buildUdta(title.trim(), artist.trim(), coverBytes)
                val delta = udta.size.toLong() - oldUdtaSize
                val length = raf.length()
                patchChunkOffsets(payload, children, movie, length, delta)
                DataOutputStream(FileOutputStream(output)).use { out ->
                    copyRange(raf, 0L, movie.offset, out)
                    val total = movie.size + delta
                    out.writeInt(if (movie.headerSize == 16) 1 else total.toInt())
                    out.writeBytes("moov")
                    if (movie.headerSize == 16) out.writeLong(total)
                    children.forEach { child ->
                        if (child.type != "udta") out.write(payload, child.offset, child.size)
                    }
                    out.write(udta)
                    copyRange(raf, movie.offset + movie.size, length, out)
                }
                output.length() == length + delta
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun readMovieBox(raf: RandomAccessFile): TopBox? {
        val length = raf.length()
        var movie: TopBox? = null
        var position = 0L
        var count = 0
        val typeBytes = ByteArray(4)
        while (position < length) {
            require(++count <= MaxBoxes && length - position >= BoxHeader)
            raf.seek(position)
            val size32 = raf.readInt().toLong() and 0xFFFFFFFFL
            raf.readFully(typeBytes)
            val type = String(typeBytes, Charsets.ISO_8859_1)
            val headerSize = if (size32 == 1L) 16 else BoxHeader
            val size = when (size32) {
                0L -> length - position
                1L -> raf.readLong()
                else -> size32
            }
            require(size >= headerSize && size <= length - position)
            require(type != "moof" && type != "mfra")
            if (type == "moov") {
                require(movie == null)
                movie = TopBox(position, headerSize, size)
            }
            position += size
        }
        return movie
    }

    private fun parseChildren(bytes: ByteArray, start: Int, end: Int): List<BoxSpan> {
        val result = mutableListOf<BoxSpan>()
        val buffer = ByteBuffer.wrap(bytes)
        var position = start
        while (position < end) {
            require(result.size < MaxBoxes && end - position >= BoxHeader)
            var size = buffer.getInt(position).toLong() and 0xFFFFFFFFL
            val type = String(bytes, position + 4, 4, Charsets.ISO_8859_1)
            var headerSize = BoxHeader
            if (size == 1L) {
                require(end - position >= 16)
                size = buffer.getLong(position + 8)
                headerSize = 16
            } else if (size == 0L) {
                size = (end - position).toLong()
                buffer.putInt(position, size.toInt())
            }
            require(size >= headerSize && size <= end - position)
            result.add(BoxSpan(position, size.toInt(), headerSize, type))
            position += size.toInt()
        }
        return result
    }

    private fun copyRange(raf: RandomAccessFile, start: Long, end: Long, out: DataOutputStream) {
        if (start == end) return
        val buffer = ByteArray(64 * 1024)
        raf.seek(start)
        var remaining = end - start
        while (remaining > 0) {
            val count = minOf(buffer.size.toLong(), remaining).toInt()
            raf.readFully(buffer, 0, count)
            out.write(buffer, 0, count)
            remaining -= count
        }
    }

    private fun patchChunkOffsets(
        bytes: ByteArray,
        children: List<BoxSpan>,
        movie: TopBox,
        length: Long,
        delta: Long,
        depth: Int = 0,
    ) {
        require(depth <= 12)
        val buffer = ByteBuffer.wrap(bytes)
        val threshold = movie.offset + movie.size
        children.forEach { box ->
            val start = box.offset + box.headerSize
            val end = box.offset + box.size
            when (box.type) {
                "stco", "co64" -> {
                    val width = if (box.type == "stco") 4 else 8
                    require(end - start >= 8 && buffer.getInt(start) == 0)
                    val count = buffer.getInt(start + 4)
                    require(count.toLong() * width == (end - start - 8).toLong())
                    repeat(count) { index ->
                        val entry = start + 8 + index * width
                        val old = if (width == 4) buffer.getInt(entry).toLong() and 0xFFFFFFFFL else buffer.getLong(entry)
                        require(old in 0 until length && (old < movie.offset || old >= threshold))
                        if (old >= threshold) {
                            val updated = Math.addExact(old, delta)
                            if (width == 4) {
                                require(updated in 0..0xFFFFFFFFL)
                                buffer.putInt(entry, updated.toInt())
                            } else {
                                buffer.putLong(entry, updated)
                            }
                        }
                    }
                }
                in containers -> patchChunkOffsets(bytes, parseChildren(bytes, start, end), movie, length, delta, depth + 1)
            }
        }
    }

    private fun buildUdta(title: String, artist: String, cover: ByteArray?): ByteArray {
        val items = mutableListOf<Triple<String, Int, ByteArray>>()
        if (title.isNotEmpty()) {
            items.add(Triple("\u00A9nam", Utf8DataType, title.toByteArray(Charsets.UTF_8)))
        }
        if (artist.isNotEmpty()) {
            items.add(Triple("\u00A9ART", Utf8DataType, artist.toByteArray(Charsets.UTF_8)))
        }
        if (cover != null && cover.isNotEmpty()) {
            val png =
                cover.size > 4 &&
                    cover[0] == 0x89.toByte() &&
                    cover[1] == 0x50.toByte() &&
                    cover[2] == 0x4E.toByte() &&
                    cover[3] == 0x47.toByte()
            items.add(Triple("covr", if (png) PngDataType else JpegDataType, cover))
        }
        val handler = hdlrPayload()
        val listSize = BoxHeader + items.sumOf { 2 * BoxHeader + 8 + it.third.size }
        val metaSize = BoxHeader + 4 + BoxHeader + handler.size + listSize
        val buffer = ByteBuffer.allocate(BoxHeader + metaSize)
        fun header(type: String, size: Int) {
            buffer.putInt(size)
            buffer.put(type.toByteArray(Charsets.ISO_8859_1))
        }
        header("udta", buffer.capacity())
        header("meta", metaSize)
        buffer.putInt(0)
        header("hdlr", BoxHeader + handler.size)
        buffer.put(handler)
        header("ilst", listSize)
        items.forEach { (type, format, bytes) ->
            header(type, 2 * BoxHeader + 8 + bytes.size)
            header("data", BoxHeader + 8 + bytes.size)
            buffer.putInt(format).putInt(0).put(bytes)
        }
        return buffer.array()
    }

    private fun hdlrPayload(): ByteArray {
        val payload = ByteArray(25)
        "mdir".toByteArray(Charsets.ISO_8859_1).copyInto(payload, 8)
        return payload
    }

}
