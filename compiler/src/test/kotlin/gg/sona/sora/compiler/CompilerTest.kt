package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import gg.sona.sora.link.ProgramResult
import gg.sona.sora.lower.UnresolvedSymbolException
import gg.sona.sora.lower.UnsupportedFeatureException
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.fileSize
import kotlin.io.path.listDirectoryEntries
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

abstract class CompilerTest(private val host: ProgramHost) {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    private val compiler = Compiler.fromSystemProperties()
    private val splitting = Compiler.fromSystemProperties(smallestSplit = 0)
    private val klibs = listOf(
        Path.of(System.getProperty("sora.test.programs"), host.target.klibName, "programs.klib"),
        Path.of(System.getProperty("sora.test.programs"), host.target.klibName, "older.klib"),
        Path.of(System.getProperty("sora.test.interop"), host.target.klibName, "shapes.klib"),
        Path.of(System.getProperty("sora.test.stdlib")),
    ) + Path.of(System.getProperty("sora.test.platform"), host.target.klibName).listDirectoryEntries()

    @BeforeEach
    fun requireHost() = assumeTrue(host.isAvailable, "${host.target} programs need a WSL distribution that starts")

    @AfterEach
    fun discardPrograms() = host.discard(directory)

    @Test
    fun helloWorld() = check("hello", "Hello, world!")

    @Test
    fun text() = check(
        "text", "Hello, Kotlin!", "Hello, null!", "Grüße, 世界 🎉", "é世", "", "", "null", "true", "false", "3", "b",
        "lone \uFFFD surrogate", "first\r\nsecond",
    )

    @Test
    fun numbers() = check(
        "numbers", "832040", "111", "56", "negative", "zero", "large even", "other", "5", "-2147483648",
        "-9223372036854775808", "-2147483648", "0", "-3", "-1", "2", "15", "-4", "1099511627776", "44", "x", "true",
        "sum: 5, long: 4000000000, flag: false",
    )

    @Test
    fun stringsSurviveCollections() {
        var text = ""
        var total = 0
        repeat(3000) {
            text += "$it,"
            total += text.length
        }
        check("allocation", "$total", "${text.length}", "9")
    }

    @Test
    fun classes() = checkRecorded("classes")

    @Test
    fun references() = checkRecorded("references")

    @Test
    fun boxes() = checkRecorded("boxes")

    @Test
    fun initialization() = checkRecorded("initialization")

    @Test
    fun guards() = checkRecorded("guards")

    @Test
    fun deferral() = checkRecorded("deferral")

    @Test
    fun associations() = checkRecorded("associations")

    @Test
    fun constants() = checkRecorded("constants")

    @Test
    fun iterations() = checkRecorded("iterations")

    @Test
    fun inheritance() = checkRecorded("inheritance")

    @Test
    fun objects() = checkRecorded("objects")

    @Test
    fun staticReferencesSurviveYoungCollections() {
        val totals = (1..5).flatMap { listOf(399999, it * (it + 1) / 2 * 11, it * (it + 1) / 2 * 100) }
        val (code, output) = run(compile("retention/main", OptimizationLevel.RELEASE))
        assertEquals(0, code)
        assertEquals(lines(totals.map(Int::toString)), output)
    }

    @Test
    fun defaults() = checkRecorded("defaults")

    @Test
    fun arrays() = checkRecorded("arrays")

    @Test
    fun closures() = checkRecorded("closures")

    @Test
    fun enums() = checkRecorded("enums")

    @Test
    fun exceptions() = checkRecorded("exceptions")

    @Test
    fun values() = checkRecorded("values")

    @Test
    fun typeTests() = checkRecorded("typetests")

    @Test
    fun locals() = checkRecorded("locals")

    @Test
    fun arrayMembers() = checkRecorded("arraymembers")

    @Test
    fun operands() = checkRecorded("operands")

    @Test
    fun barriers() = checkRecorded("barriers")

    @Test
    fun recursion() = checkRecorded("recursion")

    @Test
    fun annotations() = checkRecorded("annotations")

    @Test
    fun equalities() = checkRecorded("equalities")

    @Test
    fun reflection() = checkRecorded("reflection")

    @Test
    fun inlining() = checkRecorded("inlining")

    @Test
    fun programArguments() {
        val (code, output) = run(compile("arguments/main", OptimizationLevel.RELEASE), "plain", "with space", "caf\u00E9 \u4E2D")
        assertEquals(0, code)
        assertEquals(lines(listOf("3", "plain", "with space", "caf\u00E9 \u4E2D")), output)
    }

    @Test
    fun relocation() = check("relocation", "0")

    @Test
    fun workers() = checkRecorded("workers")

    @Test
    fun threadLocals() = checkRecorded("threadlocals")

    @Test
    fun marking() = check("marking", "[637500, 637500, 637500, 637500]", collections = NORMAL)

    @Test
    fun statistics() = checkRecorded("statistics")

    @Test
    fun traces() = checkRecorded("traces")

    @Test
    fun older() = checkRecorded("older")

    @Test
    fun coroutines() = checkRecorded("coroutines")

    @Test
    fun pointers() = checkRecorded("pointers")

    @Test
    fun transitions() = checkRecorded("transitions")

    @Test
    fun posix() = checkRecorded("posix")

    @Test
    fun interop() = checkRecorded("interop")

    @Test
    fun uncaughtFailuresAreReported() {
        checkFailure("castsWrongly", "kotlin.ClassCastException: class failures.Box cannot be cast to class failures.Marker")
        checkFailure("castsNull", "kotlin.NullPointerException")
        checkFailure("readsTooEarly", "kotlin.UninitializedPropertyAccessException: lateinit property missing has not been initialized")
        checkFailure("comparesNumbers", "kotlin.IllegalStateException: true false -262144")
        checkFailure("throws", "kotlin.IllegalStateException: state 3")
    }

    @Test
    fun genericCastsAreCheckedWhenDebugging() = checkFailure(
        "castsGenerically",
        "kotlin.ClassCastException: class failures.Box cannot be cast to class kotlin.String",
        OptimizationLevel.DEBUG,
    )

    @Test
    fun assertionsAreCheckedOnRequest() {
        val executable = host.executable(directory, "asserts")
        compiler.compile(klibs, "failures/asserts", executable, host.target, OptimizationLevel.RELEASE)
        assertEquals(lines(listOf("evaluated 0")), run(executable).output)
        compiler.compile(klibs, "failures/asserts", executable, host.target, OptimizationLevel.RELEASE, checksAssertions = true)
        assertContains(run(executable).output, "kotlin.AssertionError: evaluated 1")
    }

    @Test
    fun debugInformationNamesFunctionsAndLines() {
        val executable = host.executable(directory, "inlining")
        compiler.compile(klibs, "inlining/main", executable, host.target, OptimizationLevel.RELEASE, debuggable = true)
        assertContains(ProgramHost.WINDOWS.run(DWARF_DUMP, "--verify", executable.toString()).output, "No errors.")
        val function = ProgramHost.WINDOWS.run(DWARF_DUMP, "--name=inlining/compare", executable.toString()).output
        assertContains(function, Regex("""DW_AT_decl_file\s+\(".*Main\.kt"\)\s+DW_AT_decl_line\s+\(\d+\)"""))
    }

    @Test
    fun helloWorldIsSmall() {
        val size = compile("hello/main", OptimizationLevel.RELEASE).fileSize()
        println("${host.target} hello world: $size bytes")
        assertTrue(size < 32 * 1024)
    }

    @Test
    fun divisionByZeroStopsTheProgram() {
        val (code, output) = run(compile("failures/divides", OptimizationLevel.RELEASE))
        assertEquals(134, code)
        val lines = output.lines()
        assertEquals(listOf("before", "Uncaught Kotlin exception: kotlin.ArithmeticException"), lines.take(2))
        assertContains(lines[2], "at failures.divides(")
    }

    @Test
    fun unsupportedCodeIsRejected() {
        val vector = assertFailsWith<UnsupportedFeatureException> { compile("failures/vector", OptimizationLevel.DEBUG) }
        assertContains(vector.message.orEmpty(), "Vector128")
        val reference = assertFailsWith<UnsupportedFeatureException> { compile("failures/queriesMemory", OptimizationLevel.DEBUG) }
        assertContains(reference.message.orEmpty(), "Runtime function")
        assertFailsWith<UnresolvedSymbolException> { compile("missing/main", OptimizationLevel.DEBUG) }
    }

    protected fun checkRecorded(name: String, collections: List<Boolean> = NORMAL + true) {
        val lines = checkNotNull(CompilerTest::class.java.getResource("/$name.txt")).readText().trimEnd().lines()
        check(name, *lines.toTypedArray(), collections = collections)
    }

    private fun checkFailure(name: String, message: String, level: OptimizationLevel = OptimizationLevel.RELEASE) {
        val (code, output) = run(compile("failures/$name", level))
        assertEquals(134, code)
        val lines = output.lines()
        assertEquals("Uncaught Kotlin exception: $message", lines.first())
        assertContains(output, Regex("""\n    at failures\.\w+\(\w+\.kt:\d+\)\r?\n"""))
    }

    private fun check(name: String, vararg lines: String, collections: List<Boolean> = NORMAL + true) {
        for (level in OptimizationLevel.entries) {
            for (collectsAlways in collections) {
                val (code, output) = run(compile("$name/main", level, collectsAlways))
                assertEquals(0, code, "$level, $collectsAlways: $output")
                assertEquals(lines(lines.asList()), output, "$level, $collectsAlways")
            }
        }
        val (code, output) = run(compile("$name/main", OptimizationLevel.RELEASE, compiler = splitting))
        assertEquals(0, code, "split: $output")
        assertEquals(lines(lines.asList()), output, "split")
    }

    private fun compile(entry: String, level: OptimizationLevel, collectsAlways: Boolean = false, compiler: Compiler = this.compiler): Path {
        val executable = host.executable(directory, "${entry.replace('/', '-')}-$level")
        compiler.compile(klibs, entry, executable, host.target, level, collectsAlways, debuggable = level == OptimizationLevel.DEBUG)
        return executable
    }

    private fun run(executable: Path, vararg arguments: String): ProgramResult = host.run(executable, *arguments)

    private fun lines(texts: List<String>): String = texts.joinToString("") { "$it\r\n" }.replace("\r\n", host.lineEnding)

    protected companion object {
        val NORMAL = listOf(false)
        private val DWARF_DUMP: Path = Path.of(System.getProperty("user.home"), ".konan/dependencies/llvm-21-x86_64-windows-dev-150/bin/llvm-dwarfdump.exe")
    }
}
