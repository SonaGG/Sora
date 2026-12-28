package gg.sona.sora.klib

import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout

internal object StringDecoder {
    private const val CONTINUATION_MASK = 0x3F

    fun decode(segment: MemorySegment, start: Int, end: Int): String {
        val bytes = ByteArray(end - start)
        MemorySegment.copy(segment, ValueLayout.JAVA_BYTE, start.toLong(), bytes, 0, bytes.size)
        return decode(bytes)
    }

    fun decode(bytes: ByteArray): String {
        for (byte in bytes) if (byte < 0) return decodeWide(bytes)
        return String(bytes, Charsets.ISO_8859_1)
    }

    private fun decodeWide(bytes: ByteArray): String {
        val characters = CharArray(bytes.size)
        var length = 0
        var index = 0
        while (index < bytes.size) {
            val first = bytes[index].toInt() and 0xFF
            val size = sequenceSize(first)
            if (size == 0 || size > bytes.size - index) malformed(index)
            val codePoint = codePoint(bytes, index, first, size)
            if (codePoint < MINIMUMS[size]) malformed(index)
            if (codePoint > Character.MAX_CODE_POINT) malformed(index)
            length += Character.toChars(codePoint, characters, length)
            index += size
        }
        return String(characters, 0, length)
    }

    private fun sequenceSize(first: Int): Int = when {
        first < 0x80 -> 1
        first < 0xC0 -> 0
        first < 0xE0 -> 2
        first < 0xF0 -> 3
        first < 0xF8 -> 4
        else -> 0
    }

    private fun codePoint(bytes: ByteArray, start: Int, first: Int, size: Int): Int {
        if (size == 1) return first
        var result = first and (0x7F shr size)
        for (index in start + 1..<start + size) {
            val next = bytes[index].toInt() and 0xFF
            if (next and 0xC0 != 0x80) malformed(index)
            result = (result shl 6) or (next and CONTINUATION_MASK)
        }
        return result
    }

    private fun malformed(index: Int): Nothing = throw MalformedKlibException("Invalid string encoding at byte $index")

    private val MINIMUMS = intArrayOf(0, 0, 0x80, 0x800, 0x10000)
}
