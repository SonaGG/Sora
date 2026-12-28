package gg.sona.sora.klib

import java.lang.foreign.MemorySegment

internal object SegmentSize {
    fun of(segment: MemorySegment, name: String): Int {
        val size = segment.byteSize()
        if (size > Int.MAX_VALUE) throw MalformedKlibException("$name has $size bytes, limit is ${Int.MAX_VALUE}")
        return size.toInt()
    }
}
