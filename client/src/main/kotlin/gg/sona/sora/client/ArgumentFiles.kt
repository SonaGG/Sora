package gg.sona.sora.client

import java.io.File

object ArgumentFiles {
    fun expand(arguments: List<String>): List<String> =
        arguments.flatMap { if (it.startsWith("@")) expand(parse(File(it.substring(1)).readText())) else listOf(it) }

    fun parse(text: String): List<String> {
        val result = ArrayList<String>()
        var position = 0
        while (position < text.length) {
            if (text[position].isWhitespace()) {
                position++
                continue
            }
            val argument = StringBuilder()
            var quote: Char? = null
            while (position < text.length && (quote != null || !text[position].isWhitespace())) {
                val character = text[position++]
                when {
                    character == '\\' && position < text.length -> argument.append(text[position++])
                    character == quote -> quote = null
                    quote == null && (character == '"' || character == '\'') -> quote = character
                    else -> argument.append(character)
                }
            }
            result.add(argument.toString())
        }
        return result
    }
}
