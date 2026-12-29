package gg.sona.sora.fuzz.generate

class Lines {
    private val text = StringBuilder()
    private var depth = 0

    fun add(line: String) {
        repeat(depth) { text.append("    ") }
        text.append(line).append('\n')
    }

    fun block(header: String, footer: String = "}", content: () -> Unit) {
        add(header)
        depth++
        content()
        depth--
        add(footer)
    }

    override fun toString(): String = text.toString()
}
