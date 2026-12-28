package gg.sona.sora.conformance

import java.io.IOException
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.exists
import kotlin.io.path.readText

class SoraProcess(private val log: Path, private val level: String, private val timeoutSeconds: Long) : AutoCloseable {
    private val replies = LinkedBlockingQueue<List<String>>()
    private var process: Process? = null

    fun compile(output: Path, test: CompiledTest, klibs: List<Path>): Outcome? {
        val process = process?.takeIf(Process::isAlive) ?: start()
        try {
            process.outputWriter().apply {
                val checks = listOf(test.test.checksAssertions, test.test.requiresCastChecks).map(Boolean::toString)
                write(WireFormat.encode(listOf(output.toString(), test.entry) + checks + klibs.map(Path::toString)))
                newLine()
                flush()
            }
        } catch (failure: IOException) {
            return died(process)
        }
        val reply = replies.poll(timeoutSeconds, TimeUnit.SECONDS)
        if (reply == null) {
            close()
            return Outcome(Status.COMPILER_ERROR, "Compiler did not finish in $timeoutSeconds s")
        }
        return if (reply.isEmpty()) died(process) else outcome(reply)
    }

    override fun close() {
        process?.destroyForcibly()?.waitFor()
        process = null
    }

    private fun outcome(reply: List<String>): Outcome? {
        if (reply.first() == SoraWorker.COMPILED) return null
        val (type, message, location) = reply
        return if (type in REJECTIONS) Outcome(Status.UNSUPPORTED, message) else Outcome(Status.COMPILER_ERROR, "$type at $location: $message")
    }

    private fun died(process: Process): Outcome {
        val code = process.waitFor()
        close()
        val output = log.readText()
        val report = crashReport(process.pid().toString()).takeIf(Path::exists)?.readText().orEmpty()
        val cause = NATIVE_CRASH.find(report)?.let { "${it.groupValues[1]} in ${it.groupValues[2]}" }
            ?: "${ExitCode.describe(code)}: ${output.trim().takeLast(MAX_OUTPUT)}"
        return Outcome(Status.COMPILER_ERROR, "Compiler process died: $cause")
    }

    private fun crashReport(id: String): Path = log.resolveSibling("compiler-crash-$id.txt")

    private fun start(): Process {
        val java = ProcessHandle.current().info().command().orElseThrow()
        val properties = PROPERTIES.map { "-D$it=${System.getProperty(it)}" }
        val limits = listOf("-Xmx384m", "-Xss16m", "-XX:+UseSerialGC", "-XX:ActiveProcessorCount=1")
        val crashes = "-XX:ErrorFile=${crashReport("%p")}"
        val program = listOf("-cp", System.getProperty("java.class.path"), SoraWorker::class.java.name, level)
        val command = listOf(java) + limits + crashes + "--enable-native-access=ALL-UNNAMED" + properties + program
        val started = ProcessBuilder(command).redirectError(log.toFile()).start()
        replies.clear()
        thread(isDaemon = true, name = "replies of ${started.pid()}") {
            started.inputReader().forEachLine { line -> WireFormat.decode(line)?.let(replies::put) }
            replies.put(emptyList())
        }
        process = started
        return started
    }

    private companion object {
        const val MAX_OUTPUT = 1000
        val NATIVE_CRASH = Regex("""#\s+(EXCEPTION_\w+)[\s\S]*?# Problematic frame:\s*# \w\s+\[?([^\]\s]+)""")
        val PROPERTIES = listOf("sora.native.dir", "sora.runtime.dir", "sora.dependencies")
        val REJECTIONS = setOf("UnsupportedFeatureException", "UnresolvedSymbolException")
    }
}
