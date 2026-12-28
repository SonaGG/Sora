package gg.sona.sora.conformance

class PackageRenamer(private val base: String, private val packages: Set<String>) {
    fun rename(source: String): String {
        val header = SourceHeader(source)
        val edits = sortedMapOf<Int, String>()
        when (val range = header.packageRange) {
            null -> edits[header.start] = "package $base; "
            else -> edits[range.first] = "$base."
        }
        var bodyStart = header.packageRange?.last?.plus(1) ?: header.start
        for (path in header.imports()) {
            if (isInsideTest(path.value)) edits[path.range.first] = "$base."
            bodyStart = path.range.last + 1
        }
        packages.filter(String::isNotEmpty).forEach { name -> qualify(header.code, name, bodyStart, edits) }
        return apply(source, edits)
    }

    private fun isInsideTest(path: String): Boolean =
        packages.any { it.isNotEmpty() && (path == it || path.startsWith("$it.")) } || path.substringBefore('.') !in LIBRARY_ROOTS

    private fun qualify(code: String, name: String, start: Int, edits: MutableMap<Int, String>) {
        val pattern = Regex.escape(name)
        if ('.' !in name && Regex("""\b(?:val|var|fun|class|object)\s+$pattern\b|\b$pattern\s*(?::|->|,)""").containsMatchIn(code)) return
        val reference = Regex("""(?<![\w.`])$pattern(?=\s*\.\s*[\w`])""")
        reference.findAll(code, start).forEach { edits.putIfAbsent(it.range.first, "$base.") }
    }

    private fun apply(source: String, edits: Map<Int, String>): String = buildString {
        var position = 0
        for ((offset, text) in edits) {
            append(source, position, offset)
            append(text)
            position = offset
        }
        append(source, position, source.length)
    }

    private companion object {
        val LIBRARY_ROOTS = setOf("kotlin", "kotlinx", "platform", "java", "javax")
    }
}
