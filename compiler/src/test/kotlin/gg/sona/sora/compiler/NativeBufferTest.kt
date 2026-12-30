package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.lower.ForbiddenElementException
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class NativeBufferTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    private val compiler = Compiler.fromSystemProperties()
    private val klibs = listOf("library.klib", "programs.klib").map { Path.of(System.getProperty("sora.test.programs"), Target.host.klibName, it) }
        .plusElement(Path.of(System.getProperty("sora.test.stdlib")))

    @Test
    fun referencesAreRejected() {
        for (level in listOf(OptimizationLevel.DEBUG, OptimizationLevel.RELEASE)) {
            val failure = assertFailsWith<ForbiddenElementException> {
                compiler.compile(klibs, "forbidden.elements/main", directory.resolve("elements-$level"), Target.host, level)
            }
            assertContains(failure.message.orEmpty(), "NativeBuffer can not store kotlin.String")
        }
    }
}
