package gg.sona.sora.conformance

class PreparedTest(
    val id: String,
    val modules: List<TestModule>,
    val mainModule: String,
    val entryPackage: String,
    val arguments: List<String>,
    val optIns: List<String>,
    val needsIsolation: Boolean,
    val checksAssertions: Boolean,
    val requiresCastChecks: Boolean,
) {
    val packages: Set<String> by lazy { modules.flatMap(TestModule::files).mapTo(HashSet()) { SourceHeader(it.text).packageName } }

    val units: List<CompilationUnit> by lazy { UnitPlanner(modules).plan(mainModule) }

    fun renamed(base: String): PreparedTest {
        val renamer = PackageRenamer(base, packages)
        val renamed = modules.map { module -> module.copy(files = module.files.map { it.copy(text = renamer.rename(it.text)) }) }
        val entry = if (entryPackage.isEmpty()) base else "$base.$entryPackage"
        return PreparedTest(id, renamed, mainModule, entry, arguments, optIns, needsIsolation, checksAssertions, requiresCastChecks)
    }

    companion object {
        const val ENTRY_FUNCTION = "soraEntry"
    }
}
