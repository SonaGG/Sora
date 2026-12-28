package references

class Counter(val start: Int) {
    var total: Int = start

    fun add(amount: Int): Int = total + amount

    override fun equals(other: Any?): Boolean = other is Counter && other.start == start

    override fun hashCode(): Int = start
}
