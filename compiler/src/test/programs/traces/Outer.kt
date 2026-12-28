package traces

class Outer {
    fun run() {
        class Local(val number: Int) {
            fun act() {
                val action = object : Action {
                    override fun act() {
                        throw Error("in object $number")
                    }
                }
                action.act()
            }
        }

        val perform = { number: Int -> { listOf(1).forEach { _ -> listOf(2).map { Local(number).act() } } }() }
        perform(4)
    }

    companion object {
        val failing: Int get() = throw Error("getter")
    }
}
