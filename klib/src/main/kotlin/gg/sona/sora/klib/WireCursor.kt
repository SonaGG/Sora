package gg.sona.sora.klib

import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.nio.ByteOrder

class WireCursor {
    private var segment: MemorySegment = MemorySegment.NULL

    var position = 0
        private set

    var limit = 0
        private set

    fun reset(segment: MemorySegment, start: Int, end: Int) {
        if (start < 0 || end < start || end > segment.byteSize()) {
            throw MalformedKlibException("Range $start..$end is outside a segment of ${segment.byteSize()} bytes")
        }
        this.segment = segment
        window(start, end)
    }

    fun hasRemaining(): Boolean = position < limit

    fun byte(): Int {
        if (position >= limit) truncated()
        return segment.get(ValueLayout.JAVA_BYTE, position++.toLong()).toInt()
    }

    fun varint(): Long {
        val first = byte()
        return if (first >= 0) first.toLong() else continueVarint(first)
    }

    fun int(): Int {
        val value = varint()
        if (value != value.toInt().toLong()) throw MalformedKlibException("Integer $value at $position does not fit in 32 bits")
        return value.toInt()
    }

    fun tag(): Int {
        val value = varint()
        if (value < FIRST_TAG || value > MAX_TAG) throw MalformedKlibException("Invalid field tag $value at $position")
        return value.toInt()
    }

    fun length(): Int {
        val value = varint()
        if (value < 0 || value > limit - position) {
            throw MalformedKlibException("Length $value at $position exceeds the ${limit - position} remaining bytes")
        }
        return value.toInt()
    }

    fun fixed32(): Int {
        val start = advance(Int.SIZE_BYTES)
        return segment.get(INT, start.toLong())
    }

    fun fixed64(): Long {
        val start = advance(Long.SIZE_BYTES)
        return segment.get(LONG, start.toLong())
    }

    fun skip(wireType: Int) {
        when (wireType) {
            WireType.VARINT -> varint()
            WireType.FIXED64 -> advance(Long.SIZE_BYTES)
            WireType.LENGTH_DELIMITED -> advance(length())
            WireType.FIXED32 -> advance(Int.SIZE_BYTES)
            else -> throw MalformedKlibException("Unsupported wire type $wireType at $position")
        }
    }

    internal fun window(start: Int, end: Int) {
        position = start
        limit = end
    }

    private fun advance(count: Int): Int {
        if (count > limit - position) truncated()
        val start = position
        position = start + count
        return start
    }

    private fun continueVarint(first: Int): Long {
        var result = (first and PAYLOAD_MASK).toLong()
        var shift = PAYLOAD_BITS
        while (shift < Long.SIZE_BITS) {
            val next = byte()
            result = result or ((next and PAYLOAD_MASK).toLong() shl shift)
            if (next >= 0) return result
            shift += PAYLOAD_BITS
        }
        throw MalformedKlibException("Variable-length integer is too long at $position")
    }

    private fun truncated(): Nothing = throw MalformedKlibException("Unexpected end of data at $position, limit is $limit")

    private companion object {
        const val PAYLOAD_MASK = 0x7F
        const val PAYLOAD_BITS = 7
        const val FIRST_TAG = 8L
        const val MAX_TAG = 0xFFFF_FFFFL
        val INT: ValueLayout.OfInt = ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN)
        val LONG: ValueLayout.OfLong = ValueLayout.JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN)
    }
}
