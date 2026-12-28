package gg.sona.sora.link

import gg.sona.sora.codegen.Target
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.readText

enum class ProgramHost(val target: Target, private val extension: String, val lineEnding: String) {
    WINDOWS(Target.WINDOWS_X64, ".exe", "\r\n") {
        override fun command(executable: Path): List<String> = listOf(executable.toString())
    },
    LINUX(Target.LINUX_X64, "", "\n") {
        override fun command(executable: Path): List<String> =
            listOf("wsl.exe", "-d", DISTRIBUTION, "--cd", executable.parent.toString(), "--exec", "./${executable.fileName}")
    },
    ;

    val isAvailable: Boolean by lazy { this == WINDOWS || startsDistribution() }

    protected abstract fun command(executable: Path): List<String>

    fun executable(directory: Path, name: String): Path = directory.resolve("$name$extension")

    fun run(executable: Path, vararg arguments: String): ProgramResult {
        val log = Files.createTempFile(executable.parent, "output", ".txt")
        val process = ProcessBuilder(command(executable) + arguments)
            .directory(executable.parent.toFile())
            .redirectErrorStream(true)
            .redirectOutput(log.toFile())
            .start()
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor()
            throw AssertionError("$executable timed out")
        }
        return ProgramResult(process.exitValue(), log.readText())
    }

    private companion object {
        const val TIMEOUT_SECONDS = 20L
        const val START_TIMEOUT_SECONDS = 60L
        val DISTRIBUTION: String = System.getProperty("sora.wsl.distribution") ?: "Ubuntu"

        fun startsDistribution(): Boolean = try {
            val process = ProcessBuilder("wsl.exe", "-d", DISTRIBUTION, "--exec", "true").redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
            process.waitFor(START_TIMEOUT_SECONDS, TimeUnit.SECONDS) && process.exitValue() == 0
        } catch (_: IOException) {
            false
        }
    }
}
