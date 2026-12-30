package gg.sona.sora

import kotlin.test.Test
import kotlin.test.assertEquals

class MutexTest {
    @Test
    fun oneThreadHoldsTheLock() {
        val values = Mutex(ArrayList<Int>())
        parallel {
            repeat(8) { job { repeat(1000) { index -> values.withLock { it.add(index) } } } }
        }
        assertEquals(8000, values.withLock { it.size })
        values.close()
    }
}
