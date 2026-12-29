package gg.sona.sora.fuzz

import gg.sona.sora.fuzz.generate.Choices

class Shrinker(private val batch: Batch) {
    fun shrink(mismatch: Mismatch): Mismatch {
        var best = mismatch
        var size = maxOf(1, best.candidate.values.size / 2)
        var start = 0
        var rounds = 0
        while (rounds++ < MAX_ROUNDS) {
            val values = best.candidate.values
            val attempts = ArrayList<IntArray>()
            while (attempts.size < WIDTH && size > 0) {
                if (start >= values.size) {
                    size /= 2
                    start = 0
                    continue
                }
                attempts.addAll(attempts(values, start, size))
                start += size
            }
            if (attempts.isEmpty()) break
            val length = best.candidate.source.length
            val candidates = attempts.mapIndexed { index, choices -> Candidate("s$index", Choices.replay(choices)) }
                .filter { it.source.length < length }.distinctBy { it.source.substringAfter('\n') }
            if (candidates.isEmpty()) continue
            val smaller = batch.run(candidates, listOf(mismatch.variant)).filter { it.isTimeout == mismatch.isTimeout && (it.message == null) == (mismatch.message == null) }
                .minByOrNull { it.candidate.source.length } ?: continue
            best = smaller
            println("shrunk to ${smaller.candidate.source.lines().size} lines, ${smaller.candidate.values.size} choices")
            start = 0
            size = minOf(size * 2, maxOf(1, best.candidate.values.size / 2))
        }
        return best
    }

    private fun attempts(values: IntArray, start: Int, size: Int): List<IntArray> {
        val end = minOf(values.size, start + size)
        val removed = values.copyOfRange(0, start) + values.copyOfRange(end, values.size)
        val zeroed = values.copyOf().also { it.fill(0, start, end) }
        val halved = values.copyOf().also { for (index in start..<end) it[index] /= 2 }
        return if (size == 1) listOf(removed, zeroed, halved) else listOf(removed, zeroed)
    }

    private companion object {
        const val WIDTH = 48
        const val MAX_ROUNDS = 60
    }
}
