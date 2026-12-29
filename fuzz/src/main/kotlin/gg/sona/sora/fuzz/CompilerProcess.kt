package gg.sona.sora.fuzz

import gg.sona.sora.conformance.WireFormat
import java.io.IOException
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.io.path.readText

class CompilerProcess(private val log: Path) : AutoCloseable {
    private val replies = LinkedBlockingQueue<String>()
    private var process: Process? = null

    fun compile(request: List<String>): String? {
        val process = process?.takeIf(Process::isAlive) ?: start()
        try {
            process.outputWriter().apply {
                write(WireFormat.encode(request))
                newLine()
                flush()
            }
        } catch (_: IOException) {
            return died(process)
        }
        val reply = replies.poll(TIMEOUT, TimeUnit.SECONDS)
        if (reply == null) {
            close()
            return "The compiler did not finish in $TIMEOUT s"
        }
        return if (reply == DIED) died(process) else reply.takeIf { it != CompileWorker.COMPILED }
    }

    override fun close() {
        process?.destroyForcibly()?.waitFor()
        process = null
    }

    private fun died(process: Process): String {
        val code = process.waitFor()
        this.process = null
        return "The compiler process died with $code: ${log.readText().takeLast(MAX_LOG)}"
    }

    private fun start(): Process {
        val java = ProcessHandle.current().info().command().orElseThrow()
        val properties = PROPERTIES.map { "-D$it=${System.getProperty(it)}" }
        val command = listOf(java, "-Xmx1500m", "-Xss64m", "-XX:+UseSerialGC", "-XX:ErrorFile=$log.crash", "--enable-native-access=ALL-UNNAMED") +
            properties + listOf("-cp", System.getProperty("java.class.path"), CompileWorker::class.java.name)
        val started = ProcessBuilder(command).redirectError(log.toFile()).start()
        replies.clear()
        thread(isDaemon = true, name = "replies of ${started.pid()}") {
            started.inputReader().forEachLine { line -> WireFormat.decode(line)?.let { replies.put(it.single()) } }
            replies.put(DIED)
        }
        process = started
        return started
    }

    private companion object {
        const val TIMEOUT = 300L
        const val MAX_LOG = 2000
        const val DIED = ""
        val PROPERTIES = listOf("sora.native.dir", "sora.runtime.dir", "sora.dependencies")
    }
}
