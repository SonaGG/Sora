package gg.sona.sora.conformance

class Directives private constructor(private val values: Map<String, List<String>>) {
    operator fun contains(name: String): Boolean = name in values

    fun lines(name: String): List<String> = values[name].orEmpty().filter(String::isNotEmpty)

    fun words(name: String): List<String> = lines(name).flatMap { it.split(' ', ',', '\t') }.filter(String::isNotEmpty)

    companion object {
        private val DIRECTIVE = Regex("""^//\s*([A-Z][A-Z0-9_]+)(?::(.*)|\s*)$""")

        fun parse(text: String): Directives {
            val matches = text.lineSequence().mapNotNull { DIRECTIVE.matchEntire(it.trimEnd()) }
            return Directives(matches.groupBy({ it.groupValues[1] }, { it.groupValues[2].trim() }))
        }
    }
}
