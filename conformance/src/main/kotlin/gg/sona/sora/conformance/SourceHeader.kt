package gg.sona.sora.conformance

class SourceHeader(text: String) {
    val code: String = SourceMask(text).code
    val packageRange: IntRange?
    val packageName: String
    val start: Int

    init {
        start = skipFileAnnotations()
        val match = PACKAGE.matchAt(code, start)
        packageRange = match?.groups?.get(1)?.range
        packageName = match?.groupValues?.get(1)?.replace(SPACES, "").orEmpty()
    }

    fun imports(): Sequence<MatchGroup> = IMPORT.findAll(code, start).map { checkNotNull(it.groups[1]) }

    fun topLevel(pattern: Regex): List<MatchResult> {
        val depths = code.runningFold(0) { depth, char -> if (char == '{') depth + 1 else if (char == '}') depth - 1 else depth }
        return pattern.findAll(code).filter { depths[it.range.first] == 0 }.toList()
    }

    private fun skipFileAnnotations(): Int {
        var position = skipSpaces(0)
        while (true) {
            val annotation = FILE_ANNOTATION.matchAt(code, position) ?: return position
            position = annotation.range.last + 1
            if (annotation.value.endsWith('[')) position = skipBalanced(position - 1, '[', ']')
            else if (position < code.length && code[position] == '(') position = skipBalanced(position, '(', ')')
            position = skipSpaces(position)
        }
    }

    private fun skipBalanced(open: Int, opening: Char, closing: Char): Int {
        var depth = 0
        for (position in open..<code.length) {
            if (code[position] == opening) depth++
            if (code[position] == closing && --depth == 0) return position + 1
        }
        return code.length
    }

    private fun skipSpaces(from: Int): Int = (from..<code.length).firstOrNull { !code[it].isWhitespace() } ?: code.length

    private companion object {
        val SPACES = Regex("""\s""")
        val FILE_ANNOTATION = Regex("""@\s*file\s*:\s*(?:\[|[\w.]+)""")
        val PACKAGE = Regex("""package\s+([\w`]+(?:\s*\.\s*[\w`]+)*)""")
        val IMPORT = Regex("""(?m)^[ \t;]*import\s+([\w`]+(?:\.[\w`]+)*)""")
    }
}
