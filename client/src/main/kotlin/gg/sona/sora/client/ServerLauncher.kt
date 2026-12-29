package gg.sona.sora.client

import java.io.File
import java.io.RandomAccessFile
import java.net.Socket
import java.util.concurrent.TimeUnit

class ServerLauncher(private val installation: Installation, private val state: File) {
    fun launch(connect: () -> Socket?): Socket = synchronized(ServerLauncher) { launchAlone(connect) }

    private fun launchAlone(connect: () -> Socket?): Socket {
        state.mkdirs()
        RandomAccessFile(state.resolve(Protocol.LOCK_FILE), "rw").use { file ->
            file.channel.lock().use {
                connect()?.let { return it }
                state.resolve(Protocol.STATE_FILE).delete()
                val log = state.resolve(Protocol.LOG_FILE)
                val process = ProcessBuilder(command()).directory(state).redirectErrorStream(true).redirectOutput(log).start()
                process.outputStream.close()
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(START_TIMEOUT)
                while (System.nanoTime() < deadline) {
                    connect()?.let { return it }
                    if (!process.isAlive) throw ProgramCompilationException("The Sora server stopped at start: ${log.readText().trim()}")
                    Thread.sleep(POLL_INTERVAL)
                }
                process.destroy()
                throw ProgramCompilationException("The Sora server did not start within $START_TIMEOUT s, see $log")
            }
        }
    }

    private fun command(): List<String> {
        val directory = installation.directory
        return listOf(
            installation.java.path,
            "-Xmx2g",
            "-XX:+UseParallelGC",
            "--enable-native-access=ALL-UNNAMED",
            "--sun-misc-unsafe-memory-access=allow",
            "-Dsora.native.dir=$directory/native",
            "-Dsora.runtime.dir=$directory/runtime",
            "-Dsora.dependencies=${installation.dependencies}",
            "-cp",
            "$directory/server/*",
            "gg.sona.sora.server.Main",
            state.path,
            installation.home.path,
        )
    }

    private companion object {
        const val START_TIMEOUT = 30L
        const val POLL_INTERVAL = 20L
    }
}
