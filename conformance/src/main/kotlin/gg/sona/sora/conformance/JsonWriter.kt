package gg.sona.sora.conformance

object JsonWriter {
    fun write(value: Any?): String = StringBuilder().also { append(it, value, "") }.append('\n').toString()

    private fun append(output: StringBuilder, value: Any?, indent: String) {
        when (value) {
            null, is Number, is Boolean -> output.append(value)
            is Map<*, *> -> appendAll(output, value.entries, '{', '}', indent) { (key, element), inner ->
                appendText(output, key.toString())
                output.append(": ")
                append(output, element, inner)
            }
            is Iterable<*> -> appendAll(output, value.toList(), '[', ']', indent) { element, inner -> append(output, element, inner) }
            else -> appendText(output, value.toString())
        }
    }

    private fun <T> appendAll(output: StringBuilder, items: Collection<T>, open: Char, close: Char, indent: String, item: (T, String) -> Unit) {
        output.append(open)
        val inner = "$indent  "
        items.forEachIndexed { index, element ->
            output.append(if (index == 0) "\n" else ",\n").append(inner)
            item(element, inner)
        }
        if (items.isNotEmpty()) output.append('\n').append(indent)
        output.append(close)
    }

    private fun appendText(output: StringBuilder, text: String) {
        output.append('"')
        for (char in text) {
            when {
                char == '"' || char == '\\' -> output.append('\\').append(char)
                char == '\n' -> output.append("\\n")
                char < ' ' || char.isSurrogate() -> output.append("\\u").append(char.code.toString(16).padStart(4, '0'))
                else -> output.append(char)
            }
        }
        output.append('"')
    }
}
