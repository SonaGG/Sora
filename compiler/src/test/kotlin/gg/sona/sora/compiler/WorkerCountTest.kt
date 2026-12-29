package gg.sona.sora.compiler

import gg.sona.sora.codegen.Target
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.readBytes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class WorkerCountTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun outputDoesNotDependOnTheWorkerCount() {
        for (flags in listOf(emptyList(), listOf("-debug"))) {
            val expected = compile(1, flags)
            for (workers in WORKERS) assertContentEquals(expected, compile(workers, flags), "$workers workers, $flags")
        }
    }

    private fun compile(workers: Int, flags: List<String>): ByteArray {
        val home = directory.resolve("home-$workers-${flags.size}")
        val output = directory.resolve("program.exe")
        val properties = PROPERTIES.map { "-D$it=${System.getProperty(it)}" }
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val options = listOf("--enable-native-access=ALL-UNNAMED", "-Xss64m", "-XX:ActiveProcessorCount=$workers", "-Duser.home=$home")
        val programs = Path.of(System.getProperty("sora.test.programs"), Target.WINDOWS_X64.klibName, "programs.klib")
        val arguments = flags + listOf("$output", "coroutines/main", "$programs", System.getProperty("sora.test.stdlib"))
        val command = listOf(java) + options + properties + listOf("-cp", System.getProperty("java.class.path"), "gg.sona.sora.compiler.Main") + arguments
        val process = ProcessBuilder(command).redirectErrorStream(true).start()
        val messages = process.inputReader().readText()
        assertEquals(0, process.waitFor(), messages)
        return output.readBytes()
    }

    private companion object {
        val WORKERS = listOf(1, 2, 7)
        val PROPERTIES = listOf("sora.native.dir", "sora.runtime.dir", "sora.dependencies")
    }
}
