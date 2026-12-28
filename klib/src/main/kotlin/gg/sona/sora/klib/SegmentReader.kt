package gg.sona.sora.klib

import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.nio.ByteOrder

internal object SegmentReader {
    private val INT: ValueLayout.OfInt = ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.BIG_ENDIAN)

    fun bigEndianInt(segment: MemorySegment, offset: Int): Int = segment.get(INT, offset.toLong())

    fun byte(segment: MemorySegment, offset: Int): Int = segment.get(ValueLayout.JAVA_BYTE, offset.toLong()).toInt()
}
