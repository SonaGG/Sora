package gg.sona.sora.conformance

class BoxTestParser {
    fun parse(id: String, source: String): BoxTest {
        val text = source.replace("\r\n", "\n")
        return BoxTest(id, Directives.parse(text), modules(MARKUP.replace(text, "").replace(VALUE_CLASS_MACRO, "")))
    }

    private fun modules(text: String): List<TestModule> {
        val sections = ArrayList<TestModule>()
        var module = TestModule(DEFAULT_MODULE)
        var fileName: String? = null
        var lines = ArrayList<String>()

        fun finishFile() {
            val content = lines.joinToString("\n")
            if (fileName != null || SourceMask(content).code.isNotBlank()) {
                module = module.copy(files = module.files + TestFile(fileName ?: "main.kt", content))
            }
            fileName = null
            lines = ArrayList()
        }

        for (line in text.lineSequence()) {
            val section = SECTION.matchEntire(line)
            if (section == null) {
                lines += line
                continue
            }
            finishFile()
            if (section.groupValues[1] == "FILE") {
                fileName = section.groupValues[2].trim()
            } else {
                sections += module
                module = TestModule.parse(section.groupValues[2])
            }
        }
        finishFile()
        return (sections + module).filterIndexed { index, it -> index > 0 || it.files.isNotEmpty() }
    }

    private companion object {
        const val DEFAULT_MODULE = "main"
        const val VALUE_CLASS_MACRO = "OPTIONAL_JVM_INLINE_ANNOTATION"
        val SECTION = Regex("""^//\s*(FILE|MODULE):(.+)$""")
        val MARKUP = Regex("""<!>|<![A-Z_][^\n]*?!>""")
    }
}
