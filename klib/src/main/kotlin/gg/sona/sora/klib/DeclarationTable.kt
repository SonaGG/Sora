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
        val size = (0..<count).count { !isSkipped(it, start) }
        ids = IntArray(size)
        starts = IntArray(size)
        ends = IntArray(size)
        var position = 0
        for (record in 0..<count) if (!isSkipped(record, start)) readRecord(position++, record, start, available, headerSize)
        ascending = (1..<size).all { ids[it - 1] < ids[it] }
    }

    fun id(position: Int): Int = ids[checked(position)]

    fun start(position: Int): Int = starts[checked(position)]

    fun end(position: Int): Int = ends[checked(position)]

    fun positionOf(id: Int): Int = if (ascending) maxOf(ids.binarySearch(id), -1) else ids.indexOf(id)

    private fun fields(record: Int, start: Int): Int = start + Int.SIZE_BYTES + record * RECORD_SIZE

    private fun isSkipped(record: Int, start: Int): Boolean = SegmentReader.bigEndianInt(segment, fields(record, start)) == SKIPPED

    private fun readRecord(position: Int, record: Int, start: Int, available: Int, headerSize: Long) {
        val fields = fields(record, start)
        val offset = SegmentReader.bigEndianInt(segment, fields + Int.SIZE_BYTES)
        val size = SegmentReader.bigEndianInt(segment, fields + 2 * Int.SIZE_BYTES)
        if (offset < headerSize || size < 0 || offset.toLong() + size > available) {
            throw MalformedKlibException("Declaration $record has invalid range $offset+$size in a table of $available bytes")
        }
        ids[position] = SegmentReader.bigEndianInt(segment, fields)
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
        const val SKIPPED = -1
    }
}
