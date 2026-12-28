package gg.sona.sora.programs

internal fun sieve(): Long {
    val limit = 4_000_000
    val composite = BooleanArray(limit + 1)
    var sum = 0L
    for (candidate in 2..limit) {
        if (composite[candidate]) continue
        sum += candidate
        var multiple = candidate.toLong() * candidate
        while (multiple <= limit) {
            composite[multiple.toInt()] = true
            multiple += candidate
        }
    }
    return sum
}
