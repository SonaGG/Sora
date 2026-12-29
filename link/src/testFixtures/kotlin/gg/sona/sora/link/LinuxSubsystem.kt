package gg.sona.sora.link

import java.io.IOException
import java.nio.file.Path

internal object LinuxSubsystem {
    private const val MERGED = """exec \"$0\" \"$@\" 2>&1"""
    private val distribution: String = System.getProperty("sora.wsl.distribution") ?: "Ubuntu"
    private val session: Process? by lazy(::openSession)

    val isAvailable: Boolean by lazy {
        val process = session ?: return@lazy false
        process.outputWriter().run { write("ready\n"); flush() }
        process.inputReader().readLine() == "ready"
    }

    fun command(executable: Path): List<String> =
        listOf("wsl.exe", "-d", distribution, "--cd", executable.parent.toString(), "--exec", "sh", "-c", MERGED, "./${executable.fileName}")

    private fun openSession(): Process? = try {
        ProcessBuilder("wsl.exe", "-d", distribution, "--exec", "cat").redirectError(ProcessBuilder.Redirect.DISCARD).start()
    } catch (_: IOException) {
        null
    }
}
