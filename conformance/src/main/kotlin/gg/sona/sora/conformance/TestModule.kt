package gg.sona.sora.conformance

data class TestModule(
    val name: String,
    val dependencies: List<String> = emptyList(),
    val friends: List<String> = emptyList(),
    val refines: List<String> = emptyList(),
    val files: List<TestFile> = emptyList(),
) {
    companion object {
        private val HEADER = Regex("""([^\s(]+)\s*(?:\(([^)]*)\))?\s*(?:\(([^)]*)\))?\s*(?:\(([^)]*)\))?""")

        fun parse(header: String): TestModule {
            val match = requireNotNull(HEADER.matchEntire(header.trim())) { "Malformed module header $header" }
            val (name, dependencies, friends, refines) = match.destructured
            return TestModule(name, names(dependencies) + (names(friends) - names(dependencies).toSet()), names(friends), names(refines))
        }

        private fun names(list: String): List<String> = list.split(',').map(String::trim).filter(String::isNotEmpty)
    }
}
