package gg.sona.sora.lower

internal class TestSuites(private val program: ProgramLowering) {
    private val found = LinkedHashSet<String>()
    private val names = HashSet<String>()
    private var hasTests = false

    val warnings: List<String> get() = found.toList()

    fun initializers(libraries: List<Library>): List<Int> = libraries.flatMap(::initializers)

    private fun initializers(library: Library): List<Int> {
        val generated = library.entries.testInitializers.groupBy(DeclarationPosition::file)
        hasTests = false
        val initializers = (0..<(library.ir?.fileCount ?: 0)).flatMap { file ->
            generated[file]?.map { program.function(library.declaration(it)) } ?: listOfNotNull(create(library.source(file)))
        }
        if (initializers.isEmpty() && hasTests) found.add("None of the functions marked with kotlin.test.Test in ${library.name} can run, so the program contains no tests")
        return initializers
    }

    private fun create(source: SourceFile): Int? {
        val collector = TestCollector(program, source, found::add)
        val suites = collector.collect()
        hasTests = hasTests || collector.hasTests
        if (suites.isEmpty()) return null
        suites.firstOrNull { !names.add(it.name) }?.let { throw UnsupportedFeatureException("Several test suites called ${it.name}") }
        return program.lowered("tests:${source.unit}", Signature(emptyList(), Representation.UNIT), source.scope) { tests.register(suites) }
    }

    fun closure(suite: TestSuite, test: TestFunction, body: FunctionLowering.() -> Unit): Int {
        val invoke = checkNotNull(program.resolver.functionNamed("kotlin/Function0.invoke"))
        val name = "test:${suite.name}:${test.role}:${test.function.uniqueName}"
        val signature = Signature(listOf(Representation.REFERENCE), Representation.UNIT)
        val function = program.lowered(name, signature, test.function.scope, body = body)
        val shape = ClassShape(name, null, emptyList(), program.fields)
        val closure = Closure(listOf(invoke), function, signature, shape, 0, emptyList(), emptyList())
        return program.closures.instance(program.classes.closure(name, test.function, listOf(checkNotNull(invoke.owner)), closure))
    }
}
