package evaluated

object Failing {
    val limit = 3
    val broken = check(limit)

    private fun check(value: Int): Int = if (value > 2) throw IllegalStateException("limit $value") else value
}
