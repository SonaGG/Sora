@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ParallelTest {
    @Test
    fun visitsEveryIndex() {
        for (size in listOf(0, 1, 7, 1000)) for (grain in listOf(0, 1, 3)) {
            val visits = AtomicInt(0)
            parallelFor(0..<size, grain) { visits.incrementAndFetch() }
            assertEquals(size, visits.load())
        }
    }

    @Test
    fun fillsArrays() {
        val values = LongArray(5000)
        values.parallelFill { it * 3L }
        assertContentEquals(LongArray(5000) { it * 3L }, values)
    }

    @Test
    fun failuresLeaveAfterAllJobsEnded() {
        val ended = AtomicInt(0)
        val failure = assertFailsWith<IllegalStateException> {
            parallel {
                job { error("failed") }
                repeat(20) { job { ended.incrementAndFetch() } }
            }
        }
        assertEquals("failed", failure.message)
        assertEquals(20, ended.load())
    }

    @Test
    fun scopesCanBeNested() {
        val total = AtomicInt(0)
        parallel {
            repeat(10) { job { parallelFor(0..<100, grain = 1) { total.incrementAndFetch() } } }
        }
        assertEquals(1000, total.load())
    }
}
