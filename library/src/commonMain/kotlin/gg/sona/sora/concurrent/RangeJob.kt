@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement

internal class RangeJob(private val range: IntRange, private val grain: Int, private val action: (Int, Int) -> Unit) : () -> Unit {
    val chunks: Int = chunksOf(range, grain)
    private val next = AtomicInt(0)

    override fun invoke() {
        while (true) {
            val chunk = next.fetchAndIncrement()
            if (chunk < 0 || chunk >= chunks) return
            val first = range.first + chunk * grain
            val last = if (chunk == chunks - 1) range.last else first + grain - 1
            try {
                action(first, last)
            } catch (failure: Throwable) {
                next.store(chunks)
                throw failure
            }
        }
    }

    companion object {
        private const val CHUNKS_PER_THREAD = 4

        fun grainOf(range: IntRange, threads: Int): Int = ((sizeOf(range) - 1) / (threads * CHUNKS_PER_THREAD) + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        private fun chunksOf(range: IntRange, grain: Int): Int = ((sizeOf(range) - 1) / grain + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        private fun sizeOf(range: IntRange): Long = range.last.toLong() - range.first + 1
    }
}
