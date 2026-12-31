package mxtune.app.data

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

internal object EmbeddedLyrics {
    // shortcut: OGG/Opus embedded lyrics are not parsed, add when OGG files show up
    private const val MaxTagBytes = 2 * 1024 * 1024

    fun read(channel: FileChannel): String? {
        val size = channel.size()
        if (size < 12L) return null
        val head = readBytes(channel, 0L, 12) ?: return null
        return when {
            head.startsWithAscii(0, "ID3") -> readId3(channel, size)
            head.startsWithAscii(0, "fLaC") -> readFlac(channel, size)
            head.startsWithAscii(4, "ftyp") -> readMp4(channel, size)
            else -> null
        }
    }

    private fun ByteArray.startsWithAscii(offset: Int, value: String): Boolean {
        if (offset + value.length > size) return false
        for (i in value.indices) {
            if (this[offset + i] != value[i].code.toByte()) return false
        }
        return true
    }

    private fun readBytes(channel: FileChannel, offset: Long, length: Int): ByteArray? {
        if (offset < 0L || length < 0 || length > MaxTagBytes) return null
        val buffer = ByteBuffer.allocate(length)
        var position = offset
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer, position)
            if (read <= 0) return null
            position += read
        }
        return buffer.array()
    }

    private fun syncSafe(bytes: ByteArray, offset: Int, count: Int): Int {
        var value = 0
        for (i in 0 until count) value = (value shl 7) or (bytes[offset + i].toInt() and 0x7F)
        return value
    }

    private fun beInt(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)

    private fun be24(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            (bytes[offset + 2].toInt() and 0xFF)

    private fun beLong(bytes: ByteArray, offset: Int): Long {
        var value = 0L
        for (i in 0 until 8) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        return value
    }

    private fun deUnsync(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(bytes.size)
        var i = 0
        while (i < bytes.size) {
            val value = bytes[i]
            out.write(value.toInt())
            if (value == 0xFF.toByte() && i + 1 < bytes.size && bytes[i + 1] == 0x00.toByte()) {
                i += 2
            } else {
                i++
            }
        }
        return out.toByteArray()
    }

    private fun readId3(channel: FileChannel, fileSize: Long): String? {
        val header = readBytes(channel, 0L, 10) ?: return null
        val major = header[3].toInt() and 0xFF
        if (major !in 2..4) return null
        val flags = header[5].toInt() and 0xFF
        val tagSize = syncSafe(header, 6, 4)
        val available =
            (fileSize - 10L)
                .coerceAtMost(tagSize.toLong())
                .coerceAtMost(MaxTagBytes.toLong())
                .toInt()
        if (available <= 0) return null
        val raw = readBytes(channel, 10L, available) ?: return null
        val body = if (flags and 0x80 != 0) deUnsync(raw) else raw
        var position = 0
        if (flags and 0x40 != 0) {
            if (body.size < 4) return null
            position +=
                when (major) {
                    3 -> 4 + (beInt(body, 0).takeIf { it in 0..body.size - 4 } ?: return null)
                    4 -> syncSafe(body, 0, 4)
                    else -> 0
                }
            if (major == 2) position = 0
        }
        while (position < body.size) {
            if (major == 2) {
                if (position + 6 > body.size) break
                val id = String(body, position, 3, Charsets.ISO_8859_1)
                if (id[0] == '\u0000') break
                val frameSize = be24(body, position + 3)
                position += 6
                if (frameSize <= 0 || frameSize > body.size - position) break
                if (id == "ULT") return decodeUslt(body.copyOfRange(position, position + frameSize))
                position += frameSize
            } else {
                if (position + 10 > body.size) break
                val id = String(body, position, 4, Charsets.ISO_8859_1)
                if (id[0] == '\u0000') break
                val frameSize =
                    if (major == 4) syncSafe(body, position + 4, 4) else beInt(body, position + 4)
                position += 10
                if (frameSize <= 0 || frameSize > body.size - position) break
                if (id == "USLT") return decodeUslt(body.copyOfRange(position, position + frameSize))
                position += frameSize
            }
        }
        return null
    }

    private fun decodeUslt(payload: ByteArray): String? {
        if (payload.size <= 4) return null
        val encoding = payload[0].toInt() and 0xFF
        val charset =
            when (encoding) {
                0 -> Charsets.ISO_8859_1
                1 -> Charsets.UTF_16
                2 -> Charsets.UTF_16BE
                else -> Charsets.UTF_8
            }
        val content = String(payload, 4, payload.size - 4, charset)
        val terminator = content.indexOf('\u0000')
        val text = if (terminator >= 0) content.substring(terminator + 1) else content
        return text.trim('\u0000', '\uFEFF').trim().takeIf { it.isNotEmpty() }
    }

    private fun readFlac(channel: FileChannel, fileSize: Long): String? {
        var position = 4L
        while (position + 4L <= fileSize) {
            val header = readBytes(channel, position, 4) ?: return null
            val last = (header[0].toInt() and 0x80) != 0
            val type = header[0].toInt() and 0x7F
            val length =
                ((header[1].toInt() and 0xFF) shl 16) or
                    ((header[2].toInt() and 0xFF) shl 8) or
                    (header[3].toInt() and 0xFF)
            position += 4L
            if (type == 4) {
                if (length > MaxTagBytes) return null
                val block = readBytes(channel, position, length) ?: return null
                return parseVorbisComment(block)
            }
            position += length
            if (last) break
        }
        return null
    }

    internal fun parseVorbisComment(block: ByteArray): String? {
        var position = 0
        fun le32(): Int? {
            if (position + 4 > block.size) return null
            val value =
                (block[position].toInt() and 0xFF) or
                    ((block[position + 1].toInt() and 0xFF) shl 8) or
                    ((block[position + 2].toInt() and 0xFF) shl 16) or
                    ((block[position + 3].toInt() and 0xFF) shl 24)
            position += 4
            return value
        }
        val vendorLength = le32() ?: return null
        if (vendorLength < 0 || vendorLength > block.size - position) return null
        position += vendorLength
        val count = le32() ?: return null
        var fallback: String? = null
        for (i in 0 until count) {
            val length = le32() ?: return fallback
            if (length < 0 || length > block.size - position) return fallback
            val entry = String(block, position, length, Charsets.UTF_8)
            position += length
            val separator = entry.indexOf('=')
            if (separator <= 0) continue
            val key = entry.substring(0, separator).trim().uppercase()
            if (key == "LYRICS" || key == "UNSYNCEDLYRICS") {
                val value = entry.substring(separator + 1).trim()
                if (value.isNotEmpty()) {
                    if (key == "LYRICS") return value
                    if (fallback == null) fallback = value
                }
            }
        }
        return fallback
    }

    private fun readMp4(channel: FileChannel, fileSize: Long): String? =
        scanAtoms(channel, 0L, fileSize, 0)

    private fun scanAtoms(channel: FileChannel, start: Long, end: Long, depth: Int): String? {
        if (depth > 8) return null
        var position = start
        while (position + 8L <= end) {
            val header = readBytes(channel, position, 8) ?: return null
            var size = beInt(header, 0).toLong() and 0xFFFFFFFFL
            val type = String(header, 4, 4, Charsets.ISO_8859_1)
            var headerSize = 8L
            if (size == 1L) {
                val large = readBytes(channel, position + 8L, 8) ?: return null
                size = beLong(large, 0)
                headerSize = 16L
            } else if (size == 0L) {
                size = end - position
            }
            if (size < headerSize || size > end - position) return null
            val payloadStart = position + headerSize
            val payloadEnd = position + size
            when (type) {
                "moov", "udta", "ilst" -> scanAtoms(channel, payloadStart, payloadEnd, depth + 1)?.let { return it }
                "meta" -> {
                    val probe = readBytes(channel, payloadStart, 4)
                    val skip = if (probe != null && probe.all { it == 0.toByte() }) 4L else 0L
                    scanAtoms(channel, payloadStart + skip, payloadEnd, depth + 1)?.let { return it }
                }
                "\u00A9lyr" -> return readMp4LyricData(channel, payloadStart, payloadEnd)
            }
            position = payloadEnd
        }
        return null
    }

    private fun readMp4LyricData(channel: FileChannel, start: Long, end: Long): String? {
        var position = start
        while (position + 8L <= end) {
            val header = readBytes(channel, position, 8) ?: return null
            val size = beInt(header, 0).toLong() and 0xFFFFFFFFL
            val type = String(header, 4, 4, Charsets.ISO_8859_1)
            if (size < 8L || position + size > end) return null
            if (type == "data") {
                val length = size - 16L
                if (length <= 0L || length > MaxTagBytes) return null
                val textBytes = readBytes(channel, position + 16L, length.toInt()) ?: return null
                return String(textBytes, Charsets.UTF_8).trim('\u0000').trim().takeIf { it.isNotEmpty() }
            }
            position += size
        }
        return null
    }
}
