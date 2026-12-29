package gg.sona.sora.fuzz

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.deleteIfExists
import kotlin.io.path.readBytes

object Executor {
    private const val TIMEOUT = 60L
    private const val MAX_OUTPUT = 1 shl 20

    fun run(executable: Path, vararg arguments: String): Execution {
        val log = Files.createTempFile("fuzz", ".txt")
        try {
            val process = ProcessBuilder(listOf(executable.toString()) + arguments).redirectErrorStream(true).redirectOutput(log.toFile()).start()
            process.outputStream.close()
            val isFinished = process.waitFor(TIMEOUT, TimeUnit.SECONDS)
            if (!isFinished) process.destroyForcibly().waitFor()
            val output = log.readBytes().let { it.copyOf(minOf(it.size, MAX_OUTPUT)) }.decodeToString()
            return Execution(if (isFinished) process.exitValue() else null, withoutTraces(output))
        } finally {
            log.deleteIfExists()
        }
    }

    private fun withoutTraces(output: String): String = output.lines().filterNot { TRACE.containsMatchIn(it) }.joinToString("\n")

    private val TRACE = Regex("""^    at |^\s+\.\.\. """)
}
