package delegates

class Holder<T>(private val content: T) {
    val open by Computed { object : Base(20) {}.shift("a", 1) }
    private val hidden by lazy { object : Base(30) {}.shift("a", 1) }
    private val List<T>.extended by Computed { object : Base(40) {}.shift("a", 1) }
    private val direct by object : Seeded {
        override val seed = doubled(5)
    }
    private val nested = object {
        val inner by lazy { object : Base(50) {}.shift("a", 1) }
    }

    fun values(): List<Int> = listOf(open, hidden, listOf(content).extended, direct, nested.inner)
}
