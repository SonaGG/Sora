package fields

class Early {
    val first: String = later()
    val second: String = "second".uppercase()

    private fun later(): String = describe(second)
}
