package gg.sona.sora.link

import gg.sona.sora.codegen.CompileOptions
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.mir.MirModule
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.fileSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

abstract class EndToEndTest(protected val host: ProgramHost, private val largestExecutable: Int) {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    private val codegen = NativeCodegen(Path.of(System.getProperty("sora.native.dir")))
    private val linker = ProgramLinker.of(
        host.target,
        codegen,
        Path.of(System.getProperty("sora.runtime.dir")),
        Path.of(System.getProperty("sora.dependencies")),
    )

    @BeforeEach
    fun requireHost() = assumeTrue(host.isAvailable, "${host.target} programs can not run on this machine")

    @AfterEach
    fun discardPrograms() = host.discard(directory)

    @Test
    fun movingCollectorKeepsEveryObject() {
        for (level in OptimizationLevel.entries) {
            val (first, second, collections) = run(ListProgram(nodes = 400, stress = true).build(), "list", level)
            assertEquals(400L * 399 / 2, first, "$level")
            assertEquals(200L * 199 / 2, second, "$level")
            assertEquals(1200, collections, "$level")
        }
    }

    @Test
    fun collectsWhenTheHeapFills() {
        val (first, second, collections) = run(ListProgram(nodes = 1_000_000, stress = false).build(), "list", OptimizationLevel.RELEASE)
        assertEquals(1_000_000L * 999_999 / 2, first)
        assertEquals(500_000L * 499_999 / 2, second)
        assertTrue(collections > 0)
    }

    @Test
    fun oldObjectsKeepYoungReferencesAlive() {
        for (level in OptimizationLevel.entries) {
            val (sum, young, full) = run(BarrierProgram(iterations = 500).build(), "barrier", level)
            assertEquals(500L * 499, sum, "$level")
            val allocations = if (level == OptimizationLevel.DEBUG) 1502L else 1002L
            assertEquals(allocations, young, "$level")
            assertTrue(full in allocations / 8..allocations / 4 + 1, "$level: $full")
        }
    }

    @Test
    fun exceptionsReachTheirHandler() {
        for (level in OptimizationLevel.entries) {
            for (stress in listOf(false, true)) {
                val (sum, time) = run(ThrowProgram(iterations = 2000, depth = 10, stress).build(), "throw", level)
                assertEquals(2000L * 1999, sum, "$level")
                if (level == OptimizationLevel.RELEASE && !stress) println("${host.target} throw through 10 frames: ${time / 2000} ns")
            }
        }
    }

    @Test
    fun treesMatchTheReferenceChecksum() {
        val output = run(TreesProgram(iterations = 20).build(), "trees", OptimizationLevel.RELEASE)
        val times = output.dropLast(1).chunked(2).map { (time, checksum) ->
            assertEquals(TREES_CHECKSUM, checksum)
            time / 1e6
        }
        println("${host.target} trees: %.2f ms median, %.2f ms best, %d full collections".format(times.sorted()[10], times.min(), output.last()))
    }

    @Test
    fun binariesStaySmall() {
        val executable = link(ListProgram(nodes = 10, stress = false).build(), "list", OptimizationLevel.RELEASE)
        println("${host.target} executable size: ${executable.fileSize()} bytes")
        assertTrue(executable.fileSize() < largestExecutable)
    }

    protected fun link(program: MirModule, name: String, level: OptimizationLevel, keepsSymbols: Boolean = false): Path {
        val executable = host.executable(directory, "$name-$level")
        linker.link(listOf(codegen.compile(program, CompileOptions(host.target, level))), executable, keepsSymbols = keepsSymbols)
        return executable
    }

    private fun run(program: MirModule, name: String, level: OptimizationLevel): List<Long> {
        val (code, output) = host.run(link(program, name, level))
        assertEquals(0, code, "$level: $output")
        return output.lines().filter(String::isNotBlank).map(String::toLong)
    }

    private companion object {
        const val TREES_CHECKSUM = 64L * 32767 + 131071
    }
}
