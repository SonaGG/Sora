package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.lower.UnresolvedSymbolException
import gg.sona.sora.lower.UnsupportedFeatureException
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.fileSize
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
    private val klibs = listOf("sora.test.programs", "sora.test.stdlib").map { Path.of(System.getProperty(it)) }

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
    fun helloWorldIsSmall() {
        val size = compile("hello/main", OptimizationLevel.RELEASE).fileSize()
        println("hello world: $size bytes")
        assertTrue(size < 32 * 1024)
    }

    @Test
    fun divisionByZeroStopsTheProgram() {
        val (code, output) = run(compile("failures/divides", OptimizationLevel.RELEASE))
        assertEquals(134, code)
        assertEquals("before\r\ndivision by zero\n", output)
    }

    @Test
    fun unsupportedCodeIsRejected() {
        val constructor = assertFailsWith<UnsupportedFeatureException> { compile("failures/constructs", OptimizationLevel.DEBUG) }
        assertContains(constructor.message.orEmpty(), "CONSTRUCTOR_CALL")
        val initializer = assertFailsWith<UnsupportedFeatureException> { compile("initialized/main", OptimizationLevel.DEBUG) }
        assertContains(initializer.message.orEmpty(), "initialization")
        assertFailsWith<UnresolvedSymbolException> { compile("missing/main", OptimizationLevel.DEBUG) }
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
        compiler.compile(klibs, entry, executable, level, collectsAlways)
        return executable
    }

    private fun run(executable: Path): Pair<Int, String> {
        val log = directory.resolve("output.txt")
        val process = ProcessBuilder(executable.toString()).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        if (!process.waitFor(20, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor()
            fail("$executable timed out")
        }
        return process.exitValue() to log.readText()
    }
}
