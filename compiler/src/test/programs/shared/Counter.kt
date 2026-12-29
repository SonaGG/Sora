package shared

internal class Counter(var total: Long) {
    val names = ArrayList<String>()

    fun churn(rounds: Int): Long {
        repeat(rounds) {
            names.add("name $it")
            if (names.size > 50) names.clear()
            total += names.size + squares[it % squares.size]
        }
        return total
    }

    companion object {
        val squares by lazy { List(100) { it * it } }
    }
}
