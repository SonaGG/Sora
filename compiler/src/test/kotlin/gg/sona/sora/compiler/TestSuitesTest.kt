package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import kotlin.test.Test
import kotlin.test.assertEquals

abstract class TestSuitesTest(host: ProgramHost) : ProgramTest(host) {
    @Test
    fun testsOfOlderLanguageVersionsRun() {
        for (level in OptimizationLevel.entries) {
            for (collectsAlways in listOf(false, true)) {
                val (report, code, output) = run(extras.single(), level, collectsAlways)
                assertEquals(1, code, "$level, $collectsAlways: $output")
                val marked = output.lines().filter { it.startsWith("[") || it.startsWith(">") }.map { it.replace(DURATION, "(0 ms") }
                assertEquals(recorded("suites"), marked, "$level, $collectsAlways")
                assertEquals(UNREACHABLE, report.warnings, "$level, $collectsAlways")
            }
        }
    }

    @Test
    fun missingTestsAreReported() {
        val (report, code, output) = run("programs.klib", OptimizationLevel.DEBUG, collectsAlways = false)
        assertEquals(0, code, output)
        assertEquals(1, report.warnings.size, report.warnings.toString())
        assertEquals("so the program contains no tests", report.warnings.single().substringAfterLast(", "))
    }

    private fun run(library: String, level: OptimizationLevel, collectsAlways: Boolean): Triple<BuildReport, Int, String> {
        val executable = host.executable(directory, "$library-$level")
        val tested = klibs.filter { it.fileName.toString() == library }.toSet()
        val report = compiler.compile(klibs, "kotlin.native.internal.test/main", executable, host.target, level, collectsAlways, tested)
        val (code, output) = host.run(executable)
        return Triple(report, code, output)
    }

    private companion object {
        val DURATION = Regex("\\(\\d+ ms")
        val UNREACHABLE = listOf(
            "suites.Unreachable.sized is marked with kotlin.test.Test but never runs because it is in a class without a constructor that takes no arguments",
            "suites.Unreachable.Part.part is marked with kotlin.test.Test but never runs because it is in an inner class",
        )
    }
}
