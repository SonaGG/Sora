package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.lower.ownership.ForbiddenOwnershipException
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OwnershipTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    private val compiler = Compiler.fromSystemProperties()
    private val klibs = listOf("library.klib", "rejected.klib").map { Path.of(System.getProperty("sora.test.programs"), Target.host.klibName, it) }
        .plusElement(Path.of(System.getProperty("sora.test.stdlib")))

    @Test
    fun releaseProgramsAreRejected() = refuses(OptimizationLevel.RELEASE)

    @Test
    fun debugProgramsAreRejected() = refuses(OptimizationLevel.DEBUG)

    private fun refuses(level: OptimizationLevel) {
        val failure = assertFailsWith<ForbiddenOwnershipException> {
            compiler.compile(klibs, "rejected/main", directory.resolve("rejected-$level"), Target.host, level)
        }
        val expected = checkNotNull(javaClass.getResource("/rejected.txt")).readText().trim().replace("\r\n", "\n")
        assertEquals(expected, failure.message.orEmpty().replace(DIRECTORY, "").replace(LIBRARY, "$1"))
    }

    private companion object {
        val DIRECTORY = Regex("""(?m)^\S*[/\\](?=\w+\.kt:)""")
        val LIBRARY = Regex("""\b((?:Mutex|AutoCloseable|OwnedLists)\.kt):\d+:\d+""")
    }
}
