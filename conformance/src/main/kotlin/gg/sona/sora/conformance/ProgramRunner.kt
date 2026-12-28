package gg.sona.sora.conformance

import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.readBytes

class ProgramRunner(private val timeoutSeconds: Long) {
    fun run(executable: Path, log: Path): Outcome {
        val process = ProcessBuilder(executable.toString()).redirectErrorStream(true).redirectOutput(log.toFile()).start()
        process.outputStream.close()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly().waitFor()
            return Outcome(Status.TIMED_OUT, "Program did not finish in $timeoutSeconds s")
        }
        return outcome(process.exitValue(), log.readBytes().decodeToString().trimEnd('\r', '\n'))
    }

    private fun outcome(code: Int, output: String): Outcome {
        val result = output.lines().last().trimEnd('\r')
        return when {
            code != 0 -> Outcome(Status.CRASHED, "${ExitCode.describe(code)}: ${output.takeLast(MAX_OUTPUT)}")
            result == "OK" -> Outcome(Status.PASSED)
            else -> Outcome(Status.WRONG_RESULT, "box() returned: ${result.take(MAX_OUTPUT)}")
        }
    }

    private companion object {
        const val MAX_OUTPUT = 2000
    }
}
