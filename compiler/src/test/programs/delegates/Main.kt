package delegates

val open by Computed { object : Base(1) {}.shift("a", 1) }

private val hidden by lazy { listOf(1).map { object : Base(2) {}.shift("a", it) } }

private val String.extended by Computed { object : Base(3) {}.shift("a", 1) }

private val direct by object : Seeded {
    override val seed = doubled(4)
}

fun main() {
    class Local {
        val inner by lazy { object : Base(4) {}.shift("a", 1) }
    }

    val local by lazy { object : Base(5) {}.shift("a", 1) }
    println(listOf(open, hidden.single(), "".extended, direct, Local().inner, local))
    println(Holder("x").values())
}
