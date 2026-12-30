@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ArcTest {
    @Test
    fun closesTheValueOnce() {
        val closed = AtomicInt(0)
        val first = Arc(ClosingCounter(closed))
        val second = first.clone()
        first.close()
        assertEquals(0, closed.load())
        second.close()
        assertEquals(1, closed.load())
    }

    @Test
    fun closesTheValueOnceInSeveralThreads() {
        val closed = AtomicInt(0)
        repeat(200) {
            val shared = Arc(ClosingCounter(closed))
            parallel {
                repeat(8) {
                    val own = shared.clone()
                    job {
                        repeat(50) { own.clone().close() }
                        own.close()
                    }
                }
            }
            shared.close()
        }
        assertEquals(200, closed.load())
    }

    @Test
    fun weakReferencesEnd() {
        val arc = Arc("text")
        val weak = arc.downgrade()
        assertEquals("text", weak.upgrade()?.use { it.value })
        arc.close()
        assertNull(weak.upgrade()?.use { it.value })
    }

    @Test
    fun closingTooOftenFails() {
        val arc = Arc("text")
        arc.close()
        assertFailsWith<IllegalStateException> { arc.close() }
        assertFailsWith<IllegalStateException> { arc.clone() }
    }
}
