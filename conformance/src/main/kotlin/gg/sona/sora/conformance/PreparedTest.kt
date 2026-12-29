package gg.sona.sora.conformance

class PreparedTest(
    val id: String,
    val modules: List<TestModule>,
    val mainModule: String,
    val entryPackage: String,
    val arguments: List<String>,
    val optIns: List<String>,
    private val isStandalone: Boolean,
    val checksAssertions: Boolean,
    val requiresCastChecks: Boolean,
) {
    val packages: Set<String> by lazy { modules.flatMap(TestModule::files).mapTo(HashSet()) { SourceHeader(it.text).packageName } }

    val units: List<CompilationUnit> by lazy { UnitPlanner(modules).plan(mainModule) }

    val needsIsolation: Boolean by lazy { isStandalone || namesItsPackages || seesSomeInternals }

    private val namesItsPackages: Boolean
        get() {
            val names = packages.filter(String::isNotEmpty).ifEmpty { return false }.joinToString("|", transform = Regex::escape)
            val quoted = Regex(""""[^"\n]*(?<![\w.])(?:$names)\.\w""")
            return modules.any { module -> module.files.any { quoted.containsMatchIn(it.text) } }
        }

    private val seesSomeInternals: Boolean
        get() = modules.any { it.friends.isNotEmpty() } && units.any { !it.friends.containsAll(it.dependencies) }

    fun renamed(base: String): PreparedTest {
        val renamer = PackageRenamer(base, packages)
        val renamed = modules.map { module -> module.copy(files = module.files.map { it.copy(text = renamer.rename(it.text)) }) }
        val entry = if (entryPackage.isEmpty()) base else "$base.$entryPackage"
        return PreparedTest(id, renamed, mainModule, entry, arguments, optIns, isStandalone, checksAssertions, requiresCastChecks)
    }

    companion object {
        const val ENTRY_FUNCTION = "soraEntry"
    }
}
