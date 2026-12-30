package gg.sona.sora.gradle

internal class CommentScanner(private val text: String, private val allowsDocumentation: Boolean) {
    private var index = 0
    private var line = 1

    fun commentLines(): List<Int> {
        val lines = mutableListOf<Int>()
        while (index < text.length) {
            when {
                text.startsWith("\"\"\"", index) -> skipUntil("\"\"\"", 3)
                text[index] == '"' -> skipQuoted('"')
                text[index] == '\'' -> skipQuoted('\'')
                text.startsWith("//", index) -> {
                    lines += line
                    skipLine()
                }
                text.startsWith("/*", index) -> {
                    if (!allowsDocumentation || !text.startsWith("/**", index)) lines += line
                    skipUntil("*/", 2)
                }
                else -> advance()
            }
        }
        return lines
    }

    private fun advance() {
        if (text[index] == '\n') line++
        index++
    }

    private fun skipLine() {
        while (index < text.length && text[index] != '\n') index++
    }

    private fun skipQuoted(quote: Char) {
        advance()
        while (index < text.length && text[index] != quote && text[index] != '\n') {
            if (text[index] == '\\') index++
            if (index < text.length) advance()
        }
        if (index < text.length) advance()
    }

    private fun skipUntil(terminator: String, openingLength: Int) {
        repeat(openingLength) { advance() }
        while (index < text.length && !text.startsWith(terminator, index)) advance()
        repeat(minOf(terminator.length, text.length - index)) { advance() }
    }
}
