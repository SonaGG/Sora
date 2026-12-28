package gg.sona.sora.klib

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class WireCursorTest {
    @Test
    fun readsEveryVarintLength() {
        val values = LongArray(64) { 1L shl it } + longArrayOf(0, 127, 128, 300, -1, Long.MIN_VALUE, Long.MAX_VALUE)
        val cursor = cursor(WireWriter.message { values.forEach { varint(it) } })
        for (value in values) assertEquals(value, cursor.varint())
        assertFalse(cursor.hasRemaining())
    }

    @Test
    fun readsNegativeIntegersAsTenBytes() {
        val cursor = cursor(WireWriter.message { varint(-3) })
        assertEquals(-3, cursor.int())
        assertEquals(10, cursor.position)
    }

    @Test
    fun readsFixedValues() {
        val cursor = cursor(WireWriter.message { fixed32(1, 0x12345678).fixed64(2, -2) })
        assertEquals((1 shl 3) or WireType.FIXED32, cursor.tag())
        assertEquals(0x12345678, cursor.fixed32())
        assertEquals((2 shl 3) or WireType.FIXED64, cursor.tag())
        assertEquals(-2, cursor.fixed64())
    }

    @Test
    fun skipsEveryWireType() {
        val cursor = cursor(
            WireWriter.message { field(1, 1L shl 40).fixed32(2, 1).fixed64(3, 1).field(4, ByteArray(200)).field(5, 9) },
        )
        repeat(4) { cursor.skip(cursor.tag() and 7) }
        assertEquals(5 shl 3, cursor.tag())
        assertEquals(9, cursor.varint())
    }

    @Test
    fun rejectsTruncatedValues() {
        assertMalformed { cursor(byteArrayOf()).byte() }
        assertMalformed { cursor(byteArrayOf(-1, -1)).varint() }
        assertMalformed { cursor(ByteArray(3)).fixed32() }
        assertMalformed { cursor(ByteArray(7)).fixed64() }
        assertMalformed { cursor(byteArrayOf(5, 0, 0)).skip(WireType.LENGTH_DELIMITED) }
    }

    @Test
    fun rejectsInvalidValues() {
        assertMalformed { cursor(ByteArray(11) { -1 }).varint() }
        assertMalformed { cursor(WireWriter.message { varint(1L shl 31) }).int() }
        assertMalformed { cursor(WireWriter.message { varint(-1) }).length() }
        assertMalformed { cursor(byteArrayOf(0)).tag() }
        assertMalformed { cursor(WireWriter.message { varint(1L shl 32) }).tag() }
        for (wireType in listOf(3, 4, 6, 7)) assertMalformed { cursor(ByteArray(8)).skip(wireType) }
    }

    @Test
    fun neverReadsPastItsWindow() {
        val cursor = WireCursor()
        val segment = WireWriter.segment(ByteArray(16) { -1 })
        cursor.reset(segment, 4, 6)
        assertMalformed { cursor.varint() }
        assertMalformed { cursor.reset(segment, 4, 17) }
        assertMalformed { cursor.reset(segment, -1, 4) }
        assertMalformed { cursor.reset(segment, 5, 4) }
    }

    private fun cursor(bytes: ByteArray) = WireCursor().apply { reset(WireWriter.segment(bytes), 0, bytes.size) }

    private fun assertMalformed(action: () -> Unit) {
        assertFailsWith<MalformedKlibException> { action() }
    }
}
