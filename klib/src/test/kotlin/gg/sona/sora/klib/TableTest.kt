package gg.sona.sora.klib

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class TableTest {
    @Test
    fun readsFixedAndPackedSizes() {
        val sizes = listOf(0, 3, 200, 1)
        for (packed in listOf(false, true)) {
            val table = table(TestTables.sized(sizes.map { ByteArray(it) }, packed))
            assertEquals(sizes, List(table.size) { table.end(it) - table.start(it) })
            assertEquals(204, table.byteSize)
        }
    }

    @Test
    fun treatsEmptyRowAsEmptyTable() {
        assertEquals(0, table(byteArrayOf()).size)
        assertEquals(0, table(TestTables.sized(emptyList(), packed = false)).size)
    }

    @Test
    fun rejectsIndexesOutsideTheTable() {
        val table = table(TestTables.sized(listOf(ByteArray(1)), packed = true))
        assertMalformed { table.start(1) }
        assertMalformed { table.start(-1) }
    }

    @Test
    fun rejectsCorruptHeaders() {
        assertMalformed { table(ByteArray(3)) }
        assertMalformed { table(WireWriter.message { bigEndian(Int.MAX_VALUE) }) }
        assertMalformed { table(WireWriter.message { bigEndian(Int.MIN_VALUE) }) }
        assertMalformed { table(WireWriter.message { bigEndian(1).bigEndian(-1) }) }
        assertMalformed { table(WireWriter.message { bigEndian(2).bigEndian(Int.MAX_VALUE).bigEndian(Int.MAX_VALUE) }) }
        assertMalformed { table(WireWriter.message { bigEndian(-1).varint(1) }) }
    }

    @Test
    fun rejectsEveryTruncation() {
        for (packed in listOf(false, true)) {
            val bytes = TestTables.sized(listOf(ByteArray(5), ByteArray(300)), packed)
            for (length in 1..<bytes.size) assertMalformed { table(bytes.copyOf(length)) }
        }
    }

    @Test
    fun findsDeclarationsByIdentifier() {
        for (ids in listOf(listOf(2, 5, 9), listOf(9, 2, 5))) {
            val bytes = TestTables.declarations(ids.associateWith { ByteArray(it) })
            val table = DeclarationTable(WireWriter.segment(bytes), 0, bytes.size)
            for (id in ids) {
                val position = table.positionOf(id)
                assertEquals(id, table.id(position))
                assertEquals(id, table.end(position) - table.start(position))
            }
            assertEquals(-1, table.positionOf(3))
            assertMalformed { table.start(3) }
        }
    }

    @Test
    fun leavesOutSkippedDeclarations() {
        val bytes = TestTables.declarations(mapOf(2 to ByteArray(3), -1 to ByteArray(0), 5 to ByteArray(4)))
        val table = DeclarationTable(WireWriter.segment(bytes), 0, bytes.size)
        assertEquals(listOf(2 to 3, 5 to 4), List(table.size) { table.id(it) to table.end(it) - table.start(it) })
        assertEquals(1, table.positionOf(5))
        assertEquals(-1, table.positionOf(-1))
    }

    @Test
    fun rejectsCorruptDeclarationTables() {
        val bytes = TestTables.declarations(mapOf(1 to ByteArray(4), 2 to ByteArray(7)))
        for (length in 1..<bytes.size) {
            assertMalformed { DeclarationTable(WireWriter.segment(bytes.copyOf(length)), 0, length) }
        }
        val negative = WireWriter.message { bigEndian(1).bigEndian(0).bigEndian(-4).bigEndian(2) }
        assertMalformed { DeclarationTable(WireWriter.segment(negative), 0, negative.size) }
        val overlapping = WireWriter.message { bigEndian(1).bigEndian(0).bigEndian(4).bigEndian(2) }
        assertMalformed { DeclarationTable(WireWriter.segment(overlapping), 0, overlapping.size) }
    }

    private fun table(bytes: ByteArray) = ByteTable("test", WireWriter.segment(bytes), 0, bytes.size)

    private fun assertMalformed(action: () -> Unit) {
        assertFailsWith<MalformedKlibException> { action() }
    }
}
