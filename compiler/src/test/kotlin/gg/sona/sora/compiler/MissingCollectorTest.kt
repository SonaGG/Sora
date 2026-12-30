package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.lower.manual.MissingCollectorException
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MissingCollectorTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    private val compiler = Compiler.fromSystemProperties()
    private val klibs = listOf("library.klib", "programs.klib").map { directoryOf("programs").resolve(it) } +
        listOf(Path.of(System.getProperty("sora.test.stdlib"))) +
        directoryOf("interop").listDirectoryEntries("*.klib") +
        directoryOf("platform").listDirectoryEntries()

    @Test
    fun listsAllPlaces() {
        val failure = assertFailsWith<MissingCollectorException> { compile(OptimizationLevel.RELEASE) }
        val expected = checkNotNull(javaClass.getResource("/collected.txt")).readText().trim().replace("\r\n", "\n").replace(COUNT, "and more")
        assertEquals(expected, failure.message.orEmpty().replace(DIRECTORY, "").replace(COUNT, "and more"))
    }

    @Test
    fun debugProgramsKeepTheCollector() =
        assertEquals(listOf("gc=noop removes the collector only from optimized programs"), compile(OptimizationLevel.DEBUG).warnings.toList())

    private fun compile(level: OptimizationLevel) =
        compiler.compile(klibs, "forbidden.collected/main", directory.resolve("collected-$level.exe"), Target.host, level, collects = false)

    private fun directoryOf(property: String): Path = Path.of(System.getProperty("sora.test.$property"), Target.host.klibName)

    private companion object {
        val DIRECTORY = Regex("""[^\s(]*[/\\](?=\w+\.kt:)""")
        val COUNT = Regex("""and \d+ more objects""")
    }
}
