package gg.sona.sora.conformance

class BoxFunction(val module: TestModule, val packageName: String) {
    companion object {
        private val DECLARATION = Regex("""(?m)^[ \t]*((?:[\w@.]+[ \t\n]+)*)fun\s+box\s*\(\s*\)""")

        fun find(test: BoxTest): BoxFunction? {
            val found = test.modules.flatMap { module -> module.files.mapNotNull { find(module, it) } }
            return found.lastOrNull()
        }

        private fun find(module: TestModule, file: TestFile): BoxFunction? {
            val header = SourceHeader(file.text)
            val declarations = header.topLevel(DECLARATION).filter { "expect" !in it.groupValues[1].split(' ', '\n', '\t') }
            return if (declarations.isEmpty()) null else BoxFunction(module, header.packageName)
        }
    }
}
