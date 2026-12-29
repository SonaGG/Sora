package gg.sona.sora.conformance

import gg.sona.sora.codegen.Target
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.listDirectoryEntries

class SoraRunner(
    private val directory: Path,
    private val standardLibrary: Path,
    private val options: Options,
) : AutoCloseable {
    private val idle = ConcurrentLinkedQueue<SoraProcess>()
    private val started = ConcurrentLinkedQueue<SoraProcess>()
    private val compilerCount = AtomicInteger()
    private val programs = ProgramRunner(PROGRAM_TIMEOUT)

    init {
        directory.createDirectories()
        directory.listDirectoryEntries().forEach { it.toFile().delete() }
    }

    fun run(test: CompiledTest): Outcome {
        val compiler = idle.poll() ?: start()
        try {
            val name = test.test.id.replace(Regex("[^A-Za-z0-9]"), "_").takeLast(MAX_NAME) + "_" + test.test.id.hashCode().toHexString()
            val executable = directory.resolve("$name${Target.host.extension}")
            compiler.compile(executable, test, test.klibs + listOf(standardLibrary))?.let { return it }
            return execute(executable, directory.resolve("$name.txt"))
        } finally {
            idle.add(compiler)
        }
    }

    override fun close() = started.forEach(SoraProcess::close)

    private fun execute(executable: Path, log: Path): Outcome {
        val outcome = programs.run(executable, log)
        if (!options.keepsPrograms) {
            executable.toFile().delete()
            log.deleteIfExists()
        }
        return outcome
    }

    private fun start(): SoraProcess {
        val process = SoraProcess(directory.resolve("compiler-${compilerCount.incrementAndGet()}.log"), options.level, COMPILER_TIMEOUT)
        started.add(process)
        return process
    }

    private companion object {
        const val PROGRAM_TIMEOUT = 15L
        const val COMPILER_TIMEOUT = 60L
        const val MAX_NAME = 60
    }
}
