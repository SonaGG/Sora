package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import gg.sona.sora.lower.UnresolvedSymbolException
import gg.sona.sora.lower.UnsupportedFeatureException
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlin.io.path.fileSize
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

abstract class CompilerTest(host: ProgramHost) : ProgramTest(host) {
    @Test
    fun helloWorld() = check("hello", "Hello, world!")

    @Test
    fun text() = checkRecorded("text")

    @Test
    fun numbers() = checkRecorded("numbers")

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
    fun setup() {
        assumeTrue(klibs.any { it.name == "setup.klib" }, "This version of Kotlin has no companion blocks")
        checkRecorded("setup")
    }

    @Test
    fun staticReferencesSurviveYoungCollections() {
        val totals = (1..5).flatMap { listOf(399999, it * (it + 1) / 2 * 11, it * (it + 1) / 2 * 100) }
        val (code, output) = host.run(compile("retention/main", OptimizationLevel.RELEASE))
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
    fun collectsWithEmptyEnums() = check("vacant", "[]", "0")

    @Test
    fun exceptions() = checkRecorded("exceptions")

    @Test
    fun values() = checkRecorded("values")

    @Test
    fun lists() = checkRecorded("lists")

    @Test
    fun templates() = checkRecorded("templates")

    @Test
    fun tuples() = checkRecorded("tuples")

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
    fun naming() = checkRecorded("naming")

    @Test
    fun programArguments() {
        val (code, output) = host.run(compile("arguments/main", OptimizationLevel.RELEASE), "plain", "with space", "caf\u00E9 \u4E2D")
        assertEquals(0, code)
        assertEquals(lines(listOf("3", "plain", "with space", "caf\u00E9 \u4E2D")), output)
    }

    @Test
    fun relocation() = check("relocation", "0")

    @Test
    fun collectsWhileThreadsWaitForInput() = check("waiting", "99999", collections = NORMAL)

    @Test
    fun elementsAndSteps() = listOf("bytes", "steps", "within", "special", "constants", "requests", "evaluated", "jumps", "lifting", "probing", "growing").forEach { checkRecorded(it) }

    @Test
    fun workers() = checkRecorded("workers")

    @Test
    fun threadLocals() = checkRecorded("threadlocals")

    @Test
    fun marking() = check("marking", "[637500, 637500, 637500, 637500]", collections = NORMAL)

    @Test
    fun statistics() = checkRecorded("statistics")

    @Test
    fun youngcollections() = checkRecorded("youngcollections")

    @Test
    fun allocationfree() = checkRecorded("allocationfree", levels = listOf(OptimizationLevel.RELEASE, OptimizationLevel.AGGRESSIVE, OptimizationLevel.SIZE))

    @Test
    fun reference() = checkRecorded("reference")

    @Test
    fun ownership() = checkRecorded("ownership")

    @Test
    fun sharing() = checkRecorded("sharing")

    @Test
    fun manual() {
        checkRecorded("manual")
        for (level in listOf(OptimizationLevel.RELEASE, OptimizationLevel.AGGRESSIVE, OptimizationLevel.SIZE)) {
            assertEquals(0 to lines(recorded("manual")), host.run(compile("manual/main", level, collects = false)).let { (code, output) -> code to output })
        }
    }

    @Test
    fun traces() = checkRecorded("traces")

    @Test
    fun older() = checkRecorded("older")

    @Test
    fun captured() = checkRecorded("captured")

    @Test
    fun coroutines() = checkRecorded("coroutines")

    @Test
    fun suspensions() = checkRecorded("suspensions")

    @Test
    fun pointers() = checkRecorded("pointers")

    @Test
    fun allocations() = listOf("replacement", "prebuilt", "delayed", "promotion").forEach { checkRecorded(it) }

    @Test
    fun transitions() = checkRecorded("transitions")

    @Test
    fun posix() = checkRecorded("posix")

    @Test
    fun linksArchivesOfLibrariesWithoutCalledFunctions() = check("distance", "40", "-1", "13", "1")

    @Test
    fun interop() = checkRecorded("interop")

    @Test
    fun linksSourcesThatLibrariesCompiled() = check("sources", "108", "110", "2")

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
        assertEquals(lines(listOf("evaluated 0")), host.run(executable).output)
        compiler.compile(klibs, "failures/asserts", executable, host.target, OptimizationLevel.RELEASE, checksAssertions = true)
        assertContains(host.run(executable).output, "kotlin.AssertionError: evaluated 1")
    }

    @Test
    fun debugInformationNamesFunctionsAndLines() {
        val executable = host.executable(directory, "inlining")
        compiler.compile(klibs, "inlining/main", executable, host.target, OptimizationLevel.RELEASE, debuggable = true)
        val file = host.debugFile(executable).toString()
        assertContains(ProgramHost.runTool("llvm-dwarfdump", "--verify", file), "No errors.")
        val function = ProgramHost.runTool("llvm-dwarfdump", "--name=inlining/compare", file)
        assertContains(function, Regex("""DW_AT_decl_file\s+\(".*Main\.kt"\)\s+DW_AT_decl_line\s+\(\d+\)"""))
    }

    @Test
    fun helloWorldIsSmall() {
        val size = compile("hello/main", OptimizationLevel.RELEASE).fileSize()
        assertTrue(size < if (host.target.isMac) 64 * 1024 else 32 * 1024)
    }

    @Test
    fun divisionByZeroStopsTheProgram() {
        val (code, output) = host.run(compile("failures/divides", OptimizationLevel.RELEASE))
        assertEquals(host.failureCode, code)
        val lines = output.lines()
        assertEquals(listOf("before", "Uncaught Kotlin exception: kotlin.ArithmeticException"), lines.take(2))
        assertContains(lines[2], "at failures.divides(")
    }

    @Test
    fun unsupportedCodeIsRejected() {
        val reference = assertFailsWith<UnsupportedFeatureException> { compile("failures/locatesText", OptimizationLevel.DEBUG) }
        assertContains(reference.message.orEmpty(), "Runtime function")
        assertFailsWith<UnresolvedSymbolException> { compile("missing/main", OptimizationLevel.DEBUG) }
    }

    private fun checkFailure(name: String, message: String, level: OptimizationLevel = OptimizationLevel.RELEASE) {
        val (code, output) = host.run(compile("failures/$name", level))
        assertEquals(host.failureCode, code)
        val lines = output.lines()
        assertEquals("Uncaught Kotlin exception: $message", lines.first())
        assertEquals(output.trimEnd() + host.lineEnding, output)
        assertContains(output, Regex("""\n    at failures\.\w+\(\w+\.kt:\d+\)\r?\n"""))
    }
}
