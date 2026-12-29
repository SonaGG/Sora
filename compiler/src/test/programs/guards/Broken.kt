package guards

object Broken {
    val value = parse("x")

    private fun parse(text: String): Int = checkNotNull(text.toIntOrNull()) { "no number" }
}
