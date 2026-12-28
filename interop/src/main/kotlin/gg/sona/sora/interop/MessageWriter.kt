package gg.sona.sora.interop

import gg.sona.sora.klib.WireType

internal class MessageWriter(capacity: Int = 256) {
    var bytes = ByteArray(capacity)
        private set

    var size = 0
        private set

    fun byte(value: Int) {
        if (size == bytes.size) reserve(1)
        bytes[size++] = value.toByte()
    }

    fun varint(value: Long) {
        var rest = value
        while (rest and 0x7FL.inv() != 0L) {
            byte(rest.toInt() or 0x80)
            rest = rest ushr 7
        }
        byte(rest.toInt())
    }

    fun raw(source: ByteArray, count: Int = source.size) {
        reserve(count)
        source.copyInto(bytes, size, 0, count)
        size += count
    }

    fun bigEndian(value: Int) {
        for (shift in 24 downTo 0 step 8) byte(value ushr shift)
    }

    fun int(field: Int, value: Int) = long(field, value.toLong())

    fun long(field: Int, value: Long) {
        tag(field, WireType.VARINT)
        varint(value)
    }

    fun fixed32(field: Int, value: Int) {
        tag(field, WireType.FIXED32)
        littleEndian(value.toLong(), Int.SIZE_BYTES)
    }

    fun fixed64(field: Int, value: Long) {
        tag(field, WireType.FIXED64)
        littleEndian(value, Long.SIZE_BYTES)
    }

    fun message(field: Int, content: MessageWriter) {
        tag(field, WireType.LENGTH_DELIMITED)
        varint(content.size.toLong())
        raw(content.bytes, content.size)
    }

    inline fun message(field: Int, write: () -> Unit) {
        val start = open(field)
        write()
        close(start)
    }

    fun open(field: Int): Int {
        tag(field, WireType.LENGTH_DELIMITED)
        byte(0)
        return size
    }

    fun close(start: Int) {
        val length = size - start
        val extra = (Int.SIZE_BITS - length.countLeadingZeroBits() - 1).coerceAtLeast(0) / 7
        if (extra > 0) {
            reserve(extra)
            bytes.copyInto(bytes, start + extra, start, size)
        }
        size = start - 1
        varint(length.toLong())
        size += length
    }

    fun truncate(size: Int) {
        this.size = size
    }

    private fun tag(field: Int, wire: Int) = varint((field.toLong() shl 3) or wire.toLong())

    private fun littleEndian(value: Long, count: Int) {
        for (index in 0..<count) byte((value ushr index * 8).toInt())
    }

    private fun reserve(count: Int) {
        if (count > bytes.size - size) bytes = bytes.copyOf(maxOf(Math.addExact(size, count), size * 2))
    }
}
