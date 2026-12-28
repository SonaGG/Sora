package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.lower.UnresolvedSymbolException
import gg.sona.sora.lower.UnsupportedFeatureException
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.fileSize
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.test.fail

class CompilerTest {
    @TempDir
    lateinit var directory: Path

    private val compiler = Compiler.fromSystemProperties()
    private val klibs = listOf("sora.test.programs", "sora.test.interop", "sora.test.stdlib").map { Path.of(System.getProperty(it)) } +
        Path.of(System.getProperty("sora.test.platform")).listDirectoryEntries()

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
    fun inheritance() = checkRecorded("inheritance")

    @Test
    fun objects() = checkRecorded("objects")

    @Test
    fun staticReferencesSurviveYoungCollections() {
        val totals = (1..5).flatMap { listOf(399999, it * (it + 1) / 2 * 11, it * (it + 1) / 2 * 100) }
        val (code, output) = run(compile("retention/main", OptimizationLevel.RELEASE))
        assertEquals(0, code)
        assertEquals(totals.joinToString("") { "$it\r\n" }, output)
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
        assertEquals("3\r\nplain\r\nwith space\r\ncaf\u00E9 \u4E2D\r\n", output)
    }

    @Test
    fun traces() = checkRecorded("traces")

    @Test
    fun coroutines() = checkRecorded("coroutines")

    @Test
    fun pointers() = checkRecorded("pointers")

    @Test
    fun posix() = checkRecorded("posix")

    @Test
    fun interop() = checkRecorded("interop")

    @Test
    fun windows() = checkRecorded("windows")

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
        val executable = directory.resolve("asserts.exe")
        compiler.compile(klibs, "failures/asserts", executable, OptimizationLevel.RELEASE)
        assertEquals("evaluated 0\r\n", run(executable).second)
        compiler.compile(klibs, "failures/asserts", executable, OptimizationLevel.RELEASE, checksAssertions = true)
        assertContains(run(executable).second, "kotlin.AssertionError: evaluated 1")
    }

    @Test
    fun debugInformationNamesFunctionsAndLines() {
        val executable = directory.resolve("inlining.exe")
        compiler.compile(klibs, "inlining/main", executable, OptimizationLevel.RELEASE, debuggable = true)
        assertContains(run(DWARF_DUMP, "--verify", executable.toString()).second, "No errors.")
        val function = run(DWARF_DUMP, "--name=inlining/compare", executable.toString()).second
        assertContains(function, Regex("""DW_AT_decl_file\s+\(".*Main\.kt"\)\s+DW_AT_decl_line\s+\(\d+\)"""))
    }

    @Test
    fun helloWorldIsSmall() {
        val size = compile("hello/main", OptimizationLevel.RELEASE).fileSize()
        println("hello world: $size bytes")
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

    private fun checkRecorded(name: String) =
        check(name, *checkNotNull(javaClass.getResource("/$name.txt")).readText().trimEnd().lines().toTypedArray())

    private fun checkFailure(name: String, message: String, level: OptimizationLevel = OptimizationLevel.RELEASE) {
        val (code, output) = run(compile("failures/$name", level))
        assertEquals(134, code)
        val lines = output.lines()
        assertEquals("Uncaught Kotlin exception: $message", lines.first())
        assertContains(output, Regex("""\r\n    at failures\.\w+\(\w+\.kt:\d+\)\r\n"""))
    }

    private fun check(name: String, vararg lines: String) {
        for (level in OptimizationLevel.entries) {
            for (collectsAlways in listOf(false, true)) {
                val (code, output) = run(compile("$name/main", level, collectsAlways))
                assertEquals(0, code, "$level, $collectsAlways: $output")
                assertEquals(lines.joinToString("") { "$it\r\n" }, output, "$level, $collectsAlways")
            }
        }
    }

    private fun compile(entry: String, level: OptimizationLevel, collectsAlways: Boolean = false): Path {
        val executable = directory.resolve("${entry.replace('/', '-')}-$level.exe")
        compiler.compile(klibs, entry, executable, level, collectsAlways, debuggable = level == OptimizationLevel.DEBUG)
        return executable
    }

    private fun run(executable: Path, vararg arguments: String): Pair<Int, String> {
        val log = directory.resolve("output.txt")
        val process = ProcessBuilder(executable.toString(), *arguments).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(20, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor()
            fail("$executable timed out")
        }
        return process.exitValue() to log.readText()
    }

    private companion object {
        val DWARF_DUMP: Path = Path.of(System.getProperty("user.home"), ".konan/dependencies/llvm-21-x86_64-windows-dev-150/bin/llvm-dwarfdump.exe")
    }
}
