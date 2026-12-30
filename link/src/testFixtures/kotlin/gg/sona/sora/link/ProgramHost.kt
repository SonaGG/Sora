package gg.sona.sora.link

import gg.sona.sora.codegen.Target
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.deleteExisting
import kotlin.io.path.readText

enum class ProgramHost(val target: Target) {
    WINDOWS(Target.WINDOWS_X64),
    LINUX(Target.LINUX_X64),
    LINUX_ARM64(Target.LINUX_ARM64),
    MACOS_ARM64(Target.MACOS_ARM64),
    MACOS_X64(Target.MACOS_X64),
    ;

    val failureCode: Int = if (target.isWindows) 3 else 134

    val lineEnding: String = if (target.isWindows) "\r\n" else "\n"

    val isAvailable: Boolean by lazy { target == Target.host || emulator != null || usesSubsystem && LinuxSubsystem.isAvailable }

    private val usesSubsystem: Boolean get() = target == Target.LINUX_X64 && Target.host == Target.WINDOWS_X64

    private val emulator: List<String>? = System.getProperty("sora.emulator.${target.klibName}")?.split(' ')

    private val timeoutSeconds: Long get() = if (emulator == null) TIMEOUT_SECONDS else EMULATED_TIMEOUT_SECONDS

    fun executable(directory: Path, name: String): Path = directory.resolve(if (target.isWindows) "$name.exe" else name)

    fun debugFile(executable: Path): Path =
        if (target.isMac) executable.resolveSibling("${executable.fileName}.dSYM/Contents/Resources/DWARF/${executable.fileName}") else executable

    fun run(executable: Path, vararg arguments: String): ProgramResult {
        val log = Files.createTempFile("sora", ".txt")
        val command = if (usesSubsystem) LinuxSubsystem.command(executable) else emulator.orEmpty() + executable.toString()
        val process = ProcessBuilder(command + arguments)
            .directory(executable.parent.toFile())
            .redirectErrorStream(true)
            .redirectOutput(log.toFile())
            .start()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor()
            throw AssertionError("$executable timed out after $timeoutSeconds seconds")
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

    companion object {
        private const val DELETE_ATTEMPTS = 100
        private const val DELETE_PAUSE_MILLISECONDS = 50L
        private const val TIMEOUT_SECONDS = 180L
        private const val EMULATED_TIMEOUT_SECONDS = 180L

        val current: ProgramHost by lazy { entries.first { it.target == Target.host } }

        fun runTool(name: String, vararg arguments: String): String {
            val tool = Path.of(System.getProperty("sora.llvm.home"), "bin", if (Target.host.isWindows) "$name.exe" else name)
            return current.run(tool, *arguments).output
        }
    }
}
