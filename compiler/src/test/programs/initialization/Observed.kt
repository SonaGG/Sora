package initialization

object Observed {
    init {
        observe()
    }

    val first = 7
    val second: Long = 8

    private fun observe() = println("before: $first $second")
}
