package gg.sona.sora.conformance

class SourceMask(private val text: String) {
    private val masked = text.toCharArray()
    private var index = 0

    val code: String

    init {
        skipCode(isTemplate = false)
        code = String(masked)
    }

    private fun skipCode(isTemplate: Boolean) {
        var depth = 0
        while (index < text.length) {
            when {
                text.startsWith("//", index) -> hideUntil(text.indexOf('\n', index))
                text.startsWith("/*", index) -> hideBlockComment()
                text.startsWith(RAW_QUOTE, index) -> hideString(RAW_QUOTE)
                text[index] == '"' -> hideString("\"")
                text[index] == '\'' -> hideCharacter()
                text[index] == '`' -> index = (text.indexOf('`', index + 1).takeIf { it > 0 } ?: text.lastIndex) + 1
                else -> {
                    if (text[index] == '{') depth++
                    if (text[index] == '}' && depth-- == 0 && isTemplate) return
                    index++
                }
            }
        }
    }

    private fun hideBlockComment() {
        var depth = 0
        do {
            when {
                text.startsWith("/*", index) -> depth++
                text.startsWith("*/", index) -> depth--
                else -> {
                    hide(1)
                    continue
                }
            }
            hide(2)
        } while (depth > 0 && index < text.length)
    }

    private fun hideString(quote: String) {
        hide(quote.length)
        while (index < text.length) {
            when {
                text.startsWith(quote, index) -> {
                    hide(quote.length)
                    while (quote == RAW_QUOTE && index < text.length && text[index] == '"') hide(1)
                    return
                }
                text.startsWith("\${", index) -> {
                    hide(2)
                    skipCode(isTemplate = true)
                    hide(1)
                }
                quote != RAW_QUOTE && text[index] == '\\' -> hide(2)
                else -> hide(1)
            }
        }
    }

    private fun hideCharacter() {
        hide(1)
        while (index < text.length && text[index] != '\'' && text[index] != '\n') hide(if (text[index] == '\\') 2 else 1)
        hide(1)
    }

    private fun hideUntil(end: Int) = hide((if (end < 0) text.length else end) - index)

    private fun hide(count: Int) {
        repeat(minOf(count, text.length - index)) {
            if (masked[index] != '\n') masked[index] = ' '
            index++
        }
    }

    private companion object {
        const val RAW_QUOTE = "\"\"\""
    }
}
