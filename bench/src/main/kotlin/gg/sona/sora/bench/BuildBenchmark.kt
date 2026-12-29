package gg.sona.sora.bench

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.compiler.BuildReport
import gg.sona.sora.compiler.Compiler
import gg.sona.sora.compiler.ObjectCache
import com.sun.management.OperatingSystemMXBean
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.fileSize

class BuildBenchmark private constructor(
    private val rounds: Int,
    private val level: OptimizationLevel,
    private val output: Path,
    private val standardLibrary: Path,
) {
    private val system = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean::class.java)

    private fun run(original: Path, edited: Path) {
        val uncached = Compiler.fromSystemProperties()
        measure("clean, no cache", {}) { build(uncached, original) }
        lateinit var cache: ObjectCache
        lateinit var compiler: Compiler
        val prepare = {
            cache = ObjectCache(Files.createTempDirectory("sora-cache"))
            compiler = Compiler.fromSystemProperties(cache)
        }
        measure("clean, empty cache", prepare) { build(compiler, original) }
        val prepareEdit = {
            cache.finish()
            prepare()
            build(compiler, original)
            cache.finish()
        }
        measure("edit", prepareEdit) { build(compiler, edited) }
        measure("unchanged", {}) { build(compiler, edited) }
        cache.finish()
    }

    private fun build(compiler: Compiler, program: Path): BuildReport =
        compiler.compile(listOf(program, standardLibrary), "app/main", output, Target.WINDOWS_X64, level)

    private fun measure(name: String, prepare: () -> Unit, build: () -> BuildReport) {
        var best = Long.MAX_VALUE
        var description = ""
        repeat(rounds) {
            prepare()
            val processorStart = system.processCpuTime
            val start = System.nanoTime()
            val report = build()
            val duration = System.nanoTime() - start
            val processorTime = system.processCpuTime - processorStart
            if (duration < best) {
                best = duration
                val phases = report.nanoseconds.entries.joinToString { (phase, time) -> "${phase.name.lowercase()} ${time / NANOSECONDS}" }
                description = "($phases), ${processorTime / NANOSECONDS} ms of processor time, ${report.compiledUnits.size} units compiled"
            }
        }
        println("$name: ${best / NANOSECONDS} ms $description, ${output.fileSize()} bytes")
    }

    companion object {
        private const val NANOSECONDS = 1_000_000

        @JvmStatic
        fun main(arguments: Array<String>) {
            val (output, standardLibrary, original, edited) = arguments.drop(2).map(Path::of)
            BuildBenchmark(arguments[0].toInt(), OptimizationLevel.valueOf(arguments[1]), output, standardLibrary).run(original, edited)
        }
    }
}
