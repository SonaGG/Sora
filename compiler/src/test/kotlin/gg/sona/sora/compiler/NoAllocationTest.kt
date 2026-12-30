package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.lower.ForbiddenAllocationException
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith

class NoAllocationTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    private val compilers = listOf(Compiler.fromSystemProperties(), Compiler.fromSystemProperties(smallestSplit = 0))
    private val klibs = listOf("library.klib", "programs.klib").map { Path.of(System.getProperty("sora.test.programs"), Target.host.klibName, it) }
        .plusElement(Path.of(System.getProperty("sora.test.stdlib")))

    @Test
    fun boxes() = refuses("boxing", "forbidden.boxing/count must not allocate, but it creates kotlin/Int", "forbidden.boxing.count (", "Main.kt:9:")

    @Test
    fun arrays() = refuses("arrays", "forbidden.arrays/sum must not allocate, but it creates kotlin/IntArray", "in forbidden.arrays.squares", "in forbidden.arrays.sum")

    @Test
    fun strings() = refuses("strings", "forbidden.strings/joined must not allocate, but it calls Kotlin_String_plusImpl, which can allocate", "Main.kt:6:")

    @Test
    fun lambdas() = refuses("lambdas", "forbidden.lambdas/schedule must not allocate, but it creates a lambda", "Main.kt:9:")

    @Test
    fun virtualCalls() = refuses("virtual", "forbidden.virtual/evaluate must not allocate, but it creates kotlin/CharArray", "Copied.kt:4:", "Main.kt:6:")

    @Test
    fun returnedObjects() = refuses("returned", "forbidden.returned/split must not allocate, but it creates kotlin/Pair", "Main.kt:8:")

    @Test
    fun initializers() = refuses("initializers", "forbidden.initializers/count must not allocate, but it", "in forbidden.initializers.count (", "Main.kt:8")

    @Test
    fun suspendingFunctions() = refuses("suspending", "forbidden.suspending/next must not allocate, but it creates the state of a suspending function")

    @Test
    fun calledFunctions() = refuses("kept", "forbidden.kept/update must not allocate, but it creates forbidden.kept/Entry", "Main.kt:8:", "Main.kt:13:")

    @Test
    fun debugProgramsAreNotChecked() {
        compile(compilers.first(), "kept", OptimizationLevel.DEBUG)
    }

    private fun refuses(name: String, vararg parts: String) {
        for (compiler in compilers) {
            val failure = assertFailsWith<ForbiddenAllocationException> { compile(compiler, name, OptimizationLevel.RELEASE) }
            for (part in parts) assertContains(failure.message.orEmpty(), part)
        }
    }

    private fun compile(compiler: Compiler, name: String, level: OptimizationLevel) =
        compiler.compile(klibs, "forbidden.$name/main", directory.resolve("$name-$level.exe"), Target.host, level)
}
