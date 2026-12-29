package gg.sona.sora.fuzz

import gg.sona.sora.fuzz.generate.Choices
import java.nio.file.Path
import java.util.concurrent.Executors
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.time.TimeSource

class Session(toolchain: Toolchain, private val directory: Path, private val options: SessionOptions) : AutoCloseable {
    private val workers = Executors.newFixedThreadPool(maxOf(2, Runtime.getRuntime().availableProcessors() / 2))
    private val batch = Batch(toolchain, directory.resolve("batch"), workers, options.separately)
    private val shrinker = Shrinker(Batch(toolchain, directory.resolve("shrink"), workers, separately = true))
    private val seen = HashMap<String, Int>()

    fun run(): Boolean {
        val start = TimeSource.Monotonic.markNow()
        var seed = options.seed
        val end = options.seed + options.count
        while (seed < end && start.elapsedNow() < options.duration) {
            val seeds = seed..<minOf(end, seed + options.batch)
            val mismatches = batch.run(seeds.map { Candidate("p$it", Choices.random(it)) }, options.variants)
            seed = seeds.last + 1
            println("$seed: ${batch.executions} executions, ${batch.rejected} rejected, ${mismatches.size} mismatches, ${start.elapsedNow().inWholeSeconds} s")
            mismatches.groupBy { if (it.message == null) it.candidate.name else it.message.take(SIGNATURE) }.values.forEach(::report)
        }
        return seen.isEmpty()
    }

    override fun close() {
        workers.shutdownNow()
    }

    private fun report(mismatches: List<Mismatch>) {
        val first = mismatches.minBy { it.variant }
        val variants = mismatches.map { it.variant }.distinct().joinToString()
        println("MISMATCH ${first.candidate.name} in $variants${if (first.isTimeout) ", timed out" else ""}${first.message?.let { ": ${it.take(SIGNATURE)}" } ?: ""}")
        if (seen.merge(first.message?.take(SIGNATURE) ?: first.candidate.name, 1, Int::plus) != 1) return
        save(first, "original")
        if (options.shrinks) save(shrinker.shrink(first), "small")
    }

    private fun save(mismatch: Mismatch, suffix: String) {
        val folder = directory.resolve("failures").createDirectories()
        val name = "${options.seed}-${seen.size}-${mismatch.variant.name.lowercase()}-$suffix"
        folder.resolve("$name.kt").writeText(mismatch.candidate.source + "\nfun main() = entry()\n")
        folder.resolve("$name.txt").writeText(mismatch.message ?: "expected ${mismatch.expected?.describe()}\n\nactual ${mismatch.actual?.describe()}\n")
        println("saved $name")
    }

    private companion object {
        const val SIGNATURE = 200
    }
}
