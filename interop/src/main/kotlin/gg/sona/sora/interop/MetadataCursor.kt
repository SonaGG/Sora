package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException
import gg.sona.sora.klib.WireCursor
import gg.sona.sora.klib.WireType
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout

internal class MetadataCursor(private val segment: MemorySegment, private val range: IntRange) {
    private val cursor = WireCursor()
    private var wire = 0

    init {
        cursor.reset(segment, range.first, range.last + 1)
    }

    val position: Int get() = cursor.position

    inline fun readMessage(read: MetadataCursor.(Int) -> Unit) = readUntil(end(), read)

    inline fun nested(read: MetadataCursor.(Int) -> Unit) = readUntil(enter(), read)

    fun enter(): Int {
        expect(WireType.LENGTH_DELIMITED)
        val length = cursor.length()
        return cursor.position + length
    }

    fun end(): Int = range.last + 1

    fun nextField(): Int {
        val tag = cursor.tag()
        wire = tag and WIRE_MASK
        return tag ushr WIRE_BITS
    }

    fun range(): IntRange {
        val end = enter()
        val start = position
        advance(end - start)
        return start..<end
    }

    fun skip() = cursor.skip(wire)

    fun int(): Int {
        expect(WireType.VARINT)
        return cursor.int()
    }

    fun boolean(): Boolean = int() != 0

    fun signed(): Long {
        expect(WireType.VARINT)
        val value = cursor.varint()
        return (value ushr 1) xor -(value and 1)
    }

    fun fixed32(): Int {
        expect(WireType.FIXED32)
        return cursor.fixed32()
    }

    fun fixed64(): Long {
        expect(WireType.FIXED64)
        return cursor.fixed64()
    }

    fun text(): String {
        val range = range()
        val bytes = ByteArray(range.last + 1 - range.first)
        MemorySegment.copy(segment, ValueLayout.JAVA_BYTE, range.first.toLong(), bytes, 0, bytes.size)
        return bytes.decodeToString()
    }

    inline fun ints(add: (Int) -> Unit) {
        if (isVarint()) {
            add(int())
        } else {
            val end = enter()
            while (position < end) add(packedInt())
        }
    }

    fun isVarint(): Boolean = wire == WireType.VARINT

    fun packedInt(): Int = cursor.int()

    private inline fun readUntil(end: Int, read: MetadataCursor.(Int) -> Unit) {
        while (position < end) read(nextField())
    }

    private fun advance(count: Int) = cursor.reset(segment, position + count, range.last + 1)

    private fun expect(expected: Int) {
        if (wire != expected) throw MalformedKlibException("Metadata has wire type $wire instead of $expected at $position")
    }

    private companion object {
        const val WIRE_BITS = 3
        const val WIRE_MASK = 7
    }
}
