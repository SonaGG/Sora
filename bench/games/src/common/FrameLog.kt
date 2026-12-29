package gg.sona.sora.games.common

class FrameLog(private val warmup: Int, frames: Int) {
    private val durations = LongArray(frames)
    private var seen = 0

    val total get() = warmup + durations.size

    fun add(duration: Long) {
        if (seen >= warmup) durations[seen - warmup] = duration
        seen++
    }

    fun summary(name: String): String {
        val sorted = durations.sortedArray()
        val sum = sorted.sum()
        val values = listOf(
            "mean" to sum / sorted.size,
            "p50" to percentile(sorted, 500),
            "p95" to percentile(sorted, 950),
            "p99" to percentile(sorted, 990),
            "p999" to percentile(sorted, 999),
            "max" to sorted.last(),
        )
        return values.joinToString(" ", "$name ") { (key, value) -> "$key=$value" }
    }

    private fun percentile(sorted: LongArray, perMille: Int) = sorted[((sorted.size - 1).toLong() * perMille / 1000).toInt()]
}
