package gg.sona.sora.link

import gg.sona.sora.codegen.Target
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.deleteExisting
import kotlin.io.path.readText

enum class ProgramHost(val target: Target, private val extension: String, val lineEnding: String, val failureCode: Int) {
    WINDOWS(Target.WINDOWS_X64, ".exe", "\r\n", 3) {
        override fun command(executable: Path): List<String> = listOf(executable.toString())
    },
    LINUX(Target.LINUX_X64, "", "\n", 134) {
        override fun command(executable: Path): List<String> =
            listOf("wsl.exe", "-d", DISTRIBUTION, "--cd", executable.parent.toString(), "--exec", "sh", "-c", MERGED, "./${executable.fileName}")
    },
    ;

    val isAvailable: Boolean by lazy { this == WINDOWS || startsDistribution() }

    protected abstract fun command(executable: Path): List<String>

    fun executable(directory: Path, name: String): Path = directory.resolve("$name$extension")

    fun run(executable: Path, vararg arguments: String): ProgramResult {
        val log = Files.createTempFile("sora", ".txt")
        val process = ProcessBuilder(command(executable) + arguments)
            .directory(executable.parent.toFile())
            .redirectErrorStream(true)
            .redirectOutput(log.toFile())
            .start()
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor()
            throw AssertionError("$executable timed out")
        }
        return ProgramResult(process.exitValue(), log.readText()).also { log.deleteExisting() }
    }

    fun discard(directory: Path) {
        repeat(DELETE_ATTEMPTS) {
            if (directory.toFile().deleteRecursively()) return
            Thread.sleep(DELETE_PAUSE_MILLISECONDS)
        }
        throw AssertionError("$directory is still in use")
    }

    private companion object {
        const val DELETE_ATTEMPTS = 100
        const val DELETE_PAUSE_MILLISECONDS = 50L
        const val TIMEOUT_SECONDS = 20L
        const val MERGED = """exec \"$0\" \"$@\" 2>&1"""
        val DISTRIBUTION: String = System.getProperty("sora.wsl.distribution") ?: "Ubuntu"

        val session: Process? by lazy(::openSession)

        fun startsDistribution(): Boolean {
            val process = session ?: return false
            process.outputWriter().run { write("ready\n"); flush() }
            return process.inputReader().readLine() == "ready"
        }

        fun openSession(): Process? = try {
            ProcessBuilder("wsl.exe", "-d", DISTRIBUTION, "--exec", "cat").redirectError(ProcessBuilder.Redirect.DISCARD).start()
        } catch (_: IOException) {
            null
        }
    }
}
