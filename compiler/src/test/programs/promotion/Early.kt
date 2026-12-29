package promotion

class Early(first: Int) {
    val before = first
    private val seen = sumOfBoth(this, first)
    val after = first * 2

    fun describe() = "$before $seen $after"
}
