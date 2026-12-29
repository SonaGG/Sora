package elvis

fun main() {
    println(present(255))
    println(argument(-7))
    println(listOf(nested(3), nested(0)))
}

private fun present(value: Int): Any {
    val result: Any = value ?: run { value }
    return result
}

private fun argument(value: Long): Long = -1L * (value ?: false.let { value })

private fun nested(value: Int): String {
    val text = "${value ?: value.let { value }}"
    return text ?: text.run { this }
}
