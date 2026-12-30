package gg.sona.sora

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NativeBufferTest {
    @Test
    fun slicesReadAndWriteTheBuffer() {
        NativeBuffer(6) { it }.use { buffer ->
            val slice = buffer.exclusiveSlice(1, 5)
            slice[0] = 10
            slice.exclusiveSlice(2).fill(7)
            assertEquals(listOf(0, 10, 2, 7, 7, 5), buffer.toList())
        }
    }

    @Test
    fun indicesAreChecked() {
        NativeBuffer(4) { it }.use { buffer ->
            assertFailsWith<IndexOutOfBoundsException> { buffer[4] }
            assertFailsWith<IndexOutOfBoundsException> { buffer.slice(1, 3)[2] }
            assertFailsWith<IndexOutOfBoundsException> { buffer.slice(1, 3).slice(0, 3) }
        }
    }

    @Test
    fun jobsFillTheirOwnSlice() {
        NativeBuffer(10_000) { 0 }.use { buffer ->
            buffer.parallelSlices(grain = 100) { start, slice ->
                for (index in slice.indices) slice[index] = start + index
            }
            assertEquals(List(10_000) { it }, buffer.toList())
        }
    }
}
