package gg.sona.sora.mir

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MirBuilderTest {
    @Test
    fun parametersComeFirst() {
        val function = MirFunction("f", MirType.I64, listOf(MirType.REF, MirType.I32), 0)
        val builder = MirBuilder(function)
        assertTrue(function.isDeclaration)
        assertEquals(0, builder.startBlock())
        assertEquals(MirType.REF, function.type(builder.parameter(0)))
        assertEquals(MirType.I32, function.type(builder.parameter(1)))
        assertEquals(2, function.blockStarts[0])
    }

    @Test
    fun wideConstantsKeepAllBits() {
        val function = MirFunction("f", MirType.I64, emptyList(), 0)
        val constant = MirBuilder(function).const(MirType.I64, 0x1234_5678_9ABC_DEF0)
        val value = function.first[constant].toLong() and 0xFFFF_FFFFL or (function.second[constant].toLong() shl 32)
        assertEquals(0x1234_5678_9ABC_DEF0, value)
    }

    @Test
    fun phiOperandsArePatchedInPlace() {
        val function = MirFunction("f", MirType.I32, emptyList(), 0)
        val builder = MirBuilder(function)
        builder.startBlock()
        val phi = builder.phi(MirType.I32, 2)
        builder.setIncoming(phi, 1, 7, 9)
        assertContentEquals(intArrayOf(0, 0, 7, 9), function.extra.array().copyOf(function.extra.size))
    }

    @Test
    fun buffersGrow() {
        val buffer = IntBuffer(1)
        repeat(1000) { buffer.add(it) }
        assertEquals(1000, buffer.size)
        assertEquals(999, buffer[999])
    }
}
