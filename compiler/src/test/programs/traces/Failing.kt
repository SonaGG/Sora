package traces

class Failing {
    val size: Int = compute()

    private fun compute(): Int = error("no size")
}
