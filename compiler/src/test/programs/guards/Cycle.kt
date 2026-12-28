package guards

object Cycle {
    private var entries = IntArray(4) { it + 1 }
    private val early = total(3)
    private var bonus = 100

    fun total(rounds: Int): Int {
        var sum = 0
        for (round in 0 until rounds) sum += entries[round and 3] + bonus
        return sum
    }

    override fun toString() = "$early ${total(3)}"
}
