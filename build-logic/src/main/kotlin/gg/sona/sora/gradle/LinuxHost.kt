package gg.sona.sora.gradle

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

internal class LinuxHost(private val distribution: String) {
    fun isAvailable(): Boolean = try {
        val process = ProcessBuilder(command(File("."), "true"))
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
        if (process.waitFor(START_TIMEOUT_SECONDS, TimeUnit.SECONDS)) process.exitValue() == 0 else false.also { process.destroyForcibly() }
    } catch (_: IOException) {
        false
    }

    fun command(directory: File, vararg program: String): List<String> =
        listOf("wsl.exe", "-d", distribution, "--cd", directory.absolutePath, "--exec") + program

    private companion object {
        const val START_TIMEOUT_SECONDS = 60L
    }
}
