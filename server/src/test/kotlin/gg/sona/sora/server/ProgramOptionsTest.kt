package gg.sona.sora.server

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProgramOptionsTest {
    private val directory = Path.of("project").toAbsolutePath()

    @Test
    fun readsTheArgumentsOfTheGradlePlugin() {
        val options = ProgramOptions.parse(
            directory,
            listOf("-Xinclude=main", "-library", "first", "-l", "second", "-entry", "sample.app.main", "-opt", "-output", "app", "-produce", "program"),
        )
        assertEquals(listOf("main", "first", "second").map(directory::resolve), options.klibs)
        assertEquals("sample.app/main", options.entry)
        assertEquals(directory.resolve("app${Target.host.extension}"), options.output)
        assertEquals(OptimizationLevel.RELEASE, options.level)
    }

    @Test
    fun startsTheTestRunnerOfTheStandardLibrary() {
        val options = ProgramOptions.parse(directory, listOf("-Xinclude=tests", "-library", "main", "-generate-test-runner"))
        assertEquals("kotlin.native.internal.test/main", options.entry)
        assertEquals(setOf(directory.resolve("tests")), options.tested)
    }

    @Test
    fun findsIncludedBinaries() {
        val options = ProgramOptions.parse(directory, listOf("-Xinclude=main", "-include-binary", "native.a", "-nl", "native.bc"))
        assertEquals(listOf("native.a", "native.bc").map(directory::resolve), options.binaries)
        assertEquals(listOf(directory.resolve("main")), options.klibs)
    }

    @Test
    fun passesLinkerOptionsOn() {
        val options = ProgramOptions.parse(
            directory,
            listOf("-Xinclude=main", "-linker-options", "-lcurl  -Lnative", "-linker-option", "-lz", "-no-default-libs"),
        )
        assertEquals(listOf("-lcurl", "-Lnative", "-lz"), options.linkerOptions)
        assertFalse(options.usesPlatform)
    }

    @Test
    fun readsTheTarget() {
        val options = ProgramOptions.parse(directory, listOf("-Xinclude=main", "-target", "linux_x64", "-output", "app"))
        assertEquals(Target.LINUX_X64, options.target)
        assertEquals(directory.resolve("app.kexe"), options.output)
    }

    @Test
    fun readsDebugFlags() {
        val options = ProgramOptions.parse(directory, listOf("-Xinclude=main", "-g", "-ea"))
        assertTrue(options.debuggable)
        assertTrue(options.checksAssertions)
    }

    @Test
    fun usesTheDefaultsOfTheStockCompiler() {
        val options = ProgramOptions.parse(directory, listOf("-Xinclude=main"))
        assertEquals("/main", options.entry)
        assertEquals(directory.resolve("program${Target.host.extension}"), options.output)
        assertEquals(OptimizationLevel.DEBUG, options.level)
        assertEquals(emptyList(), options.tuning.warnings)
        assertTrue(options.usesPlatform)
        assertFalse(options.debuggable)
        assertFalse(options.checksAssertions)
    }
}
