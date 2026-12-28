package gg.sona.sora.bench

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.compiler.BuildReport
import gg.sona.sora.compiler.Compiler
import gg.sona.sora.compiler.ObjectCache
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.fileSize

object BuildBenchmark {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val rounds = arguments[0].toInt()
        val level = OptimizationLevel.valueOf(arguments[1])
        val (output, standardLibrary, original, edited) = arguments.drop(2).map(Path::of)
        val cached = Compiler.fromSystemProperties(ObjectCache(Files.createTempDirectory("sora-cache")))

        fun build(compiler: Compiler, program: Path): BuildReport =
            compiler.compile(listOf(program, standardLibrary), "app/main", output, Target.WINDOWS_X64, level)

        val clean = Compiler.fromSystemProperties()
        measure("clean", rounds, output) { build(clean, original) }
        measure("clean, filling the cache", 1, output) { build(cached, original) }
        measure("unchanged", rounds, output) { build(cached, original) }
        measure("first edit", 1, output) { build(cached, edited) }
        var turn = 0
        measure("switching between edits", rounds, output) { build(cached, if (turn++ % 2 == 0) original else edited) }
    }

    private fun measure(name: String, rounds: Int, output: Path, build: () -> BuildReport) {
        var best = Long.MAX_VALUE
        var phases = ""
        var units = 0
        repeat(rounds) {
            val start = System.nanoTime()
            val report = build()
            val duration = System.nanoTime() - start
            if (duration < best) {
                best = duration
                units = report.compiledUnits.size
                phases = report.nanoseconds.entries.joinToString { (phase, time) -> "${phase.name.lowercase()} ${time / 1_000_000}" }
            }
        }
        println("$name: ${best / 1_000_000} ms ($phases), $units units compiled, ${output.fileSize()} bytes")
    }
}
