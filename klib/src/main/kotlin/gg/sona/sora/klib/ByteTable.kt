package gg.sona.sora.klib

import java.lang.foreign.MemorySegment

class ByteTable internal constructor(
    private val name: String,
    internal val segment: MemorySegment,
    start: Int,
    end: Int,
) {
    private val offsets: IntArray = if (start == end) intArrayOf(start) else readOffsets(start, end)

    val size: Int get() = offsets.size - 1

    val byteSize: Int get() = offsets[size] - offsets[0]

    fun start(index: Int): Int {
        if (index < 0 || index >= size) throw MalformedKlibException("Index $index is outside $name of $size elements")
        return offsets[index]
    }

    fun end(index: Int): Int = offsets[index + 1]

    private fun readOffsets(start: Int, end: Int): IntArray {
        if (end - start < Int.SIZE_BYTES) throw MalformedKlibException("Header of $name is truncated")
        val header = SegmentReader.bigEndianInt(segment, start)
        val count = if (header < 0) -header else header
        val minimumEntrySize = if (header < 0) 1 else Int.SIZE_BYTES
        if (count < 0 || count.toLong() * minimumEntrySize > end - start - Int.SIZE_BYTES) {
            throw MalformedKlibException("Element count $header of $name does not fit in ${end - start} bytes")
        }
        val offsets = IntArray(count + 1)
        val dataStart = if (header < 0) {
            readPackedSizes(start + Int.SIZE_BYTES, end, offsets)
        } else {
            readFixedSizes(start + Int.SIZE_BYTES, offsets)
        }
        accumulate(offsets, dataStart, end)
        return offsets
    }

    private fun readFixedSizes(start: Int, offsets: IntArray): Int {
        for (index in 1..<offsets.size) offsets[index] = SegmentReader.bigEndianInt(segment, start + (index - 1) * Int.SIZE_BYTES)
        return start + (offsets.size - 1) * Int.SIZE_BYTES
    }

    private fun readPackedSizes(start: Int, end: Int, offsets: IntArray): Int {
        val cursor = WireCursor()
        cursor.reset(segment, start, end)
        for (index in 1..<offsets.size) offsets[index] = cursor.int()
        return cursor.position
    }

    private fun accumulate(offsets: IntArray, dataStart: Int, end: Int) {
        offsets[0] = dataStart
        for (index in 1..<offsets.size) {
            val size = offsets[index]
            val previous = offsets[index - 1]
            if (size < 0 || size > end - previous) {
                throw MalformedKlibException("Element ${index - 1} of $name has invalid size $size")
            }
            offsets[index] = previous + size
        }
    }
}
