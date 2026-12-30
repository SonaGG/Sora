@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OwnedListTest {
    private val closed = AtomicInt(0)

    @Test
    fun closesItsElements() {
        val list = filled(20)
        list[3] = ClosingCounter(closed)
        assertEquals(1, closed.load())
        list.close()
        assertEquals(21, closed.load())
    }

    @Test
    fun removedElementsBelongToTheCaller() {
        val list = filled(5)
        val removed = list.removeAt(1)
        assertEquals(4, list.size)
        assertEquals(0, closed.load())
        removed.close()
        list.close()
        assertEquals(5, closed.load())
    }

    @Test
    fun removesWhatMatches() {
        val list = filled(10)
        var index = 0
        list.removeAll { index++ % 2 == 0 }
        assertEquals(5, list.size)
        assertEquals(5, closed.load())
        list.close()
    }

    @Test
    fun checksItsIndices() {
        val list = filled(2)
        assertFailsWith<IndexOutOfBoundsException> { list.removeAt(2).close() }
        assertFailsWith<IllegalArgumentException> { OwnedList<ClosingCounter>(-1).close() }
        list.close()
    }

    private fun filled(count: Int): OwnedList<ClosingCounter> {
        val list = OwnedList<ClosingCounter>()
        repeat(count) { list.add(ClosingCounter(closed)) }
        return list
    }
}
