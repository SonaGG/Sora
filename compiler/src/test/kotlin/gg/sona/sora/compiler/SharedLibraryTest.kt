package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.io.path.createDirectories
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class SharedLibraryTest : ProgramTest(ProgramHost.current) {
    @Test
    fun javaThreadsShareTheLibrary() {
        assumeTrue(host != ProgramHost.MACOS_ARM64 && host != ProgramHost.MACOS_X64, "shared libraries for macOS are not supported")
        for ((level, collectsAlways) in CONFIGURATIONS) {
            val library = SharedLibrary(compileShared(level, collectsAlways))
            Executors.newFixedThreadPool(THREADS).use { threads ->
                val results = threads.invokeAll(List(THREADS * 3) { Callable { library.use(it.toLong(), ROUNDS) } }).map { it.get() }
                results.forEachIndexed { index, result -> assertEquals(listOf(TOTAL + index, 510, -6, 3, 111.75, 6, -1), result, "$level, $collectsAlways") }
            }
        }
    }

    private fun compileShared(level: OptimizationLevel, collectsAlways: Boolean) = Files.createTempDirectory(LIBRARIES.createDirectories(), "run").resolve("shared-$level-$collectsAlways${host.target.sharedExtension}").also {
        compiler.compile(klibs, "", it, host.target, level, collectsAlways, exporting = setOf(klibs.single { it.endsWith("programs.klib") }))
        assertContains(it.resolveSibling("shared-$level-${collectsAlways}_api.h").readText(), "int32_t shared_visit(int32_t, void*);")
    }

    private companion object {
        const val THREADS = 6
        const val ROUNDS = 200
        val LIBRARIES: Path = Path.of("build", "shared-libraries")
        val CONFIGURATIONS = listOf(OptimizationLevel.RELEASE to false, OptimizationLevel.RELEASE to true, OptimizationLevel.DEBUG to true)
        val TOTAL = (0..<ROUNDS).sumOf { (it + 1L) % 51 + (it % 100) * (it % 100) }
    }
}
