package evaluated

enum class Shape(val sides: Int) {
    ROUND(0) {
        override fun describe() = "no sides"
    },
    SQUARE(4) {
        override fun describe() = "$sides sides"
    };

    abstract fun describe(): String

    companion object {
        val largest = entries.maxOf { it.sides }
    }
}
