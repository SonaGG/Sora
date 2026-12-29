package contexts

class Holder<T>(private val content: T) {
    val open = Computed { Context(object { val size = 10 }).measure { object : Base(it.size) {}.shift("a") } }
    private val hidden by Computed { Context(object { val size = 20 }).measure { object : Base(it.size) {}.shift("a") } }
    private val List<T>.extended by Computed { Context(object { val size = 30 }).measure { object : Base(it.size) {}.shift("a") } }

    fun values(): List<Int> = listOf(open.compute(), hidden, listOf(content).extended)
}
