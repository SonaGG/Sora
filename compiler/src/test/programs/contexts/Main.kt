package contexts

val open = Computed { Context(object { val size = 1 }).measure { object : Base(it.size) {}.shift("a") } }

private val hidden by Computed {
    class Local(val size: Int)
    Context(Local(2)).measure { object : Base(it.size) {}.shift("a") }
}

private val String?.extended by Computed { Context(object { val size = 3 }).measure { object : Base(it.size) {}.shift("a") } }

private val Map<*, Int?>.first by Computed { Context(object { val size = 4 }).measure { object : Base(it.size) {}.shift("a") } }

private val Map<out Int, *>.last by Computed { Context(object { val size = 5 }).measure { object : Base(it.size) {}.shift("a") } }

fun main() {
    println(listOf(open.compute(), hidden, null.extended, emptyMap<String, Int?>().first, emptyMap<Int, String>().last))
    println(Holder("x").values())
}
