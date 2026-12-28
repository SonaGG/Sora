package gg.sona.sora.klib

import java.lang.foreign.MemorySegment

internal class DeclarationTable(val segment: MemorySegment, start: Int, end: Int) {
    private val ids: IntArray
    private val starts: IntArray
    private val ends: IntArray
    private val ascending: Boolean

    val size: Int get() = ids.size

    init {
        val available = end - start
        if (available in 1..<Int.SIZE_BYTES) throw MalformedKlibException("Header of the declaration table is truncated")
        val count = if (available == 0) 0 else SegmentReader.bigEndianInt(segment, start)
        val headerSize = Int.SIZE_BYTES + count.toLong() * RECORD_SIZE
        if (count < 0 || count > 0 && headerSize > available) {
            throw MalformedKlibException("Declaration count $count does not fit in $available bytes")
        }
        ids = IntArray(count)
        starts = IntArray(count)
        ends = IntArray(count)
        for (position in 0..<count) readRecord(position, start, available, headerSize)
        ascending = (1..<count).all { ids[it - 1] < ids[it] }
    }

    fun id(position: Int): Int = ids[checked(position)]

    fun start(position: Int): Int = starts[checked(position)]

    fun end(position: Int): Int = ends[checked(position)]

    fun positionOf(id: Int): Int = if (ascending) maxOf(ids.binarySearch(id), -1) else ids.indexOf(id)

    private fun readRecord(position: Int, start: Int, available: Int, headerSize: Long) {
        val record = start + Int.SIZE_BYTES + position * RECORD_SIZE
        val offset = SegmentReader.bigEndianInt(segment, record + Int.SIZE_BYTES)
        val size = SegmentReader.bigEndianInt(segment, record + 2 * Int.SIZE_BYTES)
        if (offset < headerSize || size < 0 || offset.toLong() + size > available) {
            throw MalformedKlibException("Declaration $position has invalid range $offset+$size in a table of $available bytes")
        }
        ids[position] = SegmentReader.bigEndianInt(segment, record)
        starts[position] = start + offset
        ends[position] = start + offset + size
    }

    private fun checked(position: Int): Int {
        if (position < 0 || position >= ids.size) {
            throw MalformedKlibException("Declaration $position is outside a table of ${ids.size} declarations")
        }
        return position
    }

    private companion object {
        const val RECORD_SIZE = 3 * Int.SIZE_BYTES
    }
}
