package gg.sona.sora.conformance

class Reasons(private val packages: Set<String>) {
    fun describe(outcome: Outcome): String = when (outcome.status) {
        Status.PASSED -> ""
        Status.UNSUPPORTED -> rejection(outcome.detail)
        Status.WRONG_RESULT -> withoutValues(outcome.detail)
        Status.TIMED_OUT -> outcome.detail
        Status.CRASHED -> crash(outcome.detail)
        Status.COMPILER_ERROR -> withoutValues(withoutTestNames(outcome.detail.lines().first()))
    }

    private fun rejection(detail: String): String =
        if (LOCAL_NOT_FOUND.matches(detail)) "Local declaration was not found in any library"
        else withoutTestNames(detail.removeSuffix(" is not supported yet"))

    private fun crash(detail: String): String {
        val exception = EXCEPTION.findAll(detail).lastOrNull() ?: return exit(detail)
        return "Uncaught ${withoutTestNames(exception.groupValues[1])}: ${withoutValues(withoutTestNames(exception.groupValues[2]))}".removeSuffix(": ")
    }

    private fun exit(detail: String): String {
        val (code, output) = detail.split(": ", limit = 2)
        return "$code: ${withoutValues(withoutTestNames(output.lines().lastOrNull(String::isNotBlank).orEmpty()))}".removeSuffix(": ")
    }

    private fun withoutTestNames(text: String): String {
        val withoutDeclarations = DECLARATION.replace(text) { if (it.groupValues[1].replace('/', '.') in packages) "<test>" else it.value }
        val named = packages.filter(String::isNotEmpty).sortedByDescending(String::length)
        return named.fold(withoutDeclarations) { result, name -> result.replace(Regex("""(?<![\w.])${Regex.escape(name)}(?:\.[\w$]+)+|(?<= in )${Regex.escape(name)}(?![\w.])"""), "<test>") }
            .replace("in the root package", "in <test>").replace(LOCAL, "<local>")
    }

    private fun withoutValues(text: String): String = text.replace(NUMBER, "N").take(MAX_LENGTH).trim()

    private companion object {
        const val MAX_LENGTH = 160
        val EXCEPTION = Regex("""Uncaught Kotlin exception: ([\w.$]+)(?:: )?([^\r\n]*)""")
        val DECLARATION = Regex("""(?<![\w./])([\w.]*)/[\w<][^\s,;]*""")
        val LOCAL = Regex("""local(?:#\d+)+""")
        val LOCAL_NOT_FOUND = Regex("""\S+#\d+ was not found in any library""")
        val NUMBER = Regex("""(?<![\w.])-?\d+(?:\.\d+)?\b|@[0-9a-f]{3,}\b|0x[0-9a-fA-F]+""")
    }
}
