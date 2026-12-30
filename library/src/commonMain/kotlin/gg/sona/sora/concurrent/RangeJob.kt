@file:OptIn(ExperimentalAtomicApi::class)

package gg.sona.sora.concurrent

import gg.sona.sora.owning
import gg.sona.sora.reclaim
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement

internal class RangeJob(private val start: Int, private val end: Int, private val grain: Int, private val action: (Int, Int) -> Unit) : () -> Unit {
    val chunks: Int = chunksOf(start, end, grain)
    private val next = owning(AtomicInt(0))

    override fun invoke() {
        while (true) {
            val chunk = next.fetchAndIncrement()
            if (chunk < 0 || chunk >= chunks) return
            val first = start + chunk * grain
            val last = if (chunk == chunks - 1) end else first + grain - 1
            try {
                action(first, last)
            } catch (failure: Throwable) {
                next.store(chunks)
                throw failure
            }
        }
    }

    fun dispose() = reclaim(next)

    companion object {
        private const val CHUNKS_PER_THREAD = 4

        fun grainOf(start: Int, end: Int, threads: Int): Int = ((sizeOf(start, end) - 1) / (threads * CHUNKS_PER_THREAD) + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        private fun chunksOf(start: Int, end: Int, grain: Int): Int = ((sizeOf(start, end) - 1) / grain + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        private fun sizeOf(start: Int, end: Int): Long = end.toLong() - start + 1
    }
}
