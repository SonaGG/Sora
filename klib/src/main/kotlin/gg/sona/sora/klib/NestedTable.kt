package gg.sona.sora.klib

import java.lang.foreign.MemorySegment

internal class NestedTable(private val name: String, private val segment: MemorySegment) {
    private val rows = ByteTable(name, segment, 0, SegmentSize.of(segment, name))

    val rowCount: Int get() = rows.size

    fun row(index: Int): ByteTable = ByteTable(name, segment, rows.start(index), rows.end(index))

    fun declarationRow(index: Int): DeclarationTable = DeclarationTable(segment, rows.start(index), rows.end(index))
}
