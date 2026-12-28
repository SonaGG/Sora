package gg.sona.sora.conformance

class TestPreparer {
    private val coroutines = helper("CoroutineHelpers.kt")
    private val types = helper("TypeHelpers.kt")
    private val backend = helper("BackendHelper.kt")

    fun prepare(test: BoxTest): PreparedTest {
        val box = checkNotNull(BoxFunction.find(test))
        val launcher = TestFile("SoraEntry.kt", launcher(box.packageName))
        val withLauncher = test.modules.map { if (it === box.module) it.copy(files = it.files + launcher) else it }
        val isInKotlinPackage = test.modules.any { module -> module.files.any { SourceHeader(it.text).packageName.startsWith("kotlin") } }
        return PreparedTest(
            id = test.id,
            modules = withHelpers(withLauncher, helpers(test)),
            mainModule = box.module.name,
            entryPackage = box.packageName,
            arguments = arguments(test.directives),
            optIns = test.directives.words("OPT_IN"),
            needsIsolation = isInKotlinPackage || test.isMultiplatform || STANDALONE.any { it in test.directives },
            checksAssertions = test.checksAssertions,
            requiresCastChecks = test.requiresCastChecks,
        )
    }

    private fun helpers(test: BoxTest): List<TestFile> = buildList {
        if ("WITH_COROUTINES" in test.directives) add(coroutines)
        if ("CHECK_TYPE_WITH_EXACT" in test.directives) add(types)
        if (test.modules.any { module -> module.files.any { "BACKEND_UNDER_TEST" in it.text } }) add(backend)
    }

    private fun withHelpers(modules: List<TestModule>, helpers: List<TestFile>): List<TestModule> = when {
        helpers.isEmpty() -> modules
        modules.size == 1 -> listOf(modules.single().copy(files = modules.single().files + helpers))
        else -> listOf(TestModule(SUPPORT, files = helpers)) + modules.map { it.copy(dependencies = it.dependencies + SUPPORT) }
    }

    private fun arguments(directives: Directives): List<String> = buildList {
        directives.words("LANGUAGE").filter { it != "+NewInference" }.mapTo(this) { "-XXLanguage:$it" }
        directives.lines("FREE_COMPILER_ARGS").flatMapTo(this) { it.split(' ') }
        directives.words("RETURN_VALUE_CHECKER_MODE").mapTo(this) { "-Xreturn-value-checker=${it.lowercase()}" }
        if ("ALLOW_KOTLIN_PACKAGE" in directives) add("-Xallow-kotlin-package")
    }.distinct().sorted()

    private fun launcher(packageName: String): String {
        val header = if (packageName.isEmpty()) "" else "package $packageName\n\n"
        return "${header}fun ${PreparedTest.ENTRY_FUNCTION}() {\n    kotlin.io.println(box())\n}\n"
    }

    private fun helper(name: String): TestFile =
        TestFile(name, checkNotNull(javaClass.getResource("/helpers/$name")).readText().replace("\r\n", "\n"))

    private companion object {
        const val SUPPORT = "support"
        val STANDALONE = listOf("NATIVE_STANDALONE", "ASSERTIONS_MODE", "FILECHECK_STAGE")
    }
}
