package gg.sona.sora.fuzz

import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.deleteRecursively
import kotlin.io.path.writeText

class Batch(private val toolchain: Toolchain, private val directory: Path, private val workers: ExecutorService, private val separately: Boolean) {
    private val executed = AtomicInteger()
    val executions: Int get() = executed.get()
    var rejected = 0
        private set

    @OptIn(kotlin.io.path.ExperimentalPathApi::class)
    fun run(candidates: List<Candidate>, variants: List<Variant>): List<Mismatch> {
        directory.deleteRecursively()
        directory.createDirectories()
        val library = directory.resolve("programs.klib")
        val accepted = library(candidates, library)
        if (accepted.isEmpty()) return emptyList()
        val stock = directory.resolve("stock.exe")
        toolchain.stock(library, ENTRY, stock)?.let {
            println("stock compiler: ${it.take(MAX_REPORT)}")
            rejected += accepted.size
            return emptyList()
        }
        val expected = parallel(accepted.indices.toList()) { Executor.run(stock, "$it") }
        val compiled = if (separately) emptyList() else parallel(variants) { it to toolchain.sora(it, library, ENTRY, executable(it)) }
        val (joined, failed) = compiled.partition { it.second == null }
        val alone = if (separately) variants else failed.map { it.first }
        return joined.flatMap { compare(accepted, expected, it.first) } + alone.flatMap { separate(accepted, expected, library, it) }
    }

    private fun compare(candidates: List<Candidate>, expected: List<Execution>, variant: Variant): List<Mismatch> {
        val positions = candidates.indices.filter { expected[it].code != null }
        val actual = parallel(positions) { Executor.run(executable(variant), "$it") }
        return positions.indices.mapNotNull { check(candidates[positions[it]], variant, expected[positions[it]], actual[it]) }
    }

    private fun separate(candidates: List<Candidate>, expected: List<Execution>, library: Path, variant: Variant): List<Mismatch> =
        parallel(candidates.indices.filter { expected[it].code != null }) { index ->
            val candidate = candidates[index]
            val executable = directory.resolve("${candidate.name}-${variant.name.lowercase()}.exe")
            val failure = toolchain.sora(variant, library, "${candidate.name}.entry", executable)
            if (failure != null) return@parallel Mismatch(candidate, variant, null, null, failure)
            val actual = Executor.run(executable)
            executable.deleteIfExists()
            check(candidate, variant, expected[index], actual)
        }.filterNotNull()

    private fun check(candidate: Candidate, variant: Variant, expected: Execution, actual: Execution): Mismatch? {
        executed.incrementAndGet()
        return if (actual == expected) null else Mismatch(candidate, variant, expected, actual, null)
    }

    private fun library(candidates: List<Candidate>, output: Path): List<Candidate> {
        var accepted = candidates
        while (accepted.isNotEmpty()) {
            val sources = accepted.map { candidate -> directory.resolve("${candidate.name}.kt").also { it.writeText(candidate.source) } }
            val main = directory.resolve("main.kt")
            main.writeText(dispatcher(accepted))
            val errors = toolchain.library(sources.plusElement(main), output) ?: return accepted
            val broken = ERROR.findAll(errors).map { it.groupValues[1] }.toSet()
            println("frontend: ${errors.lines().filter { ERROR.containsMatchIn(it) }.distinctBy { it.substringAfter("error:") }.joinToString("\n").ifEmpty { errors }.take(MAX_REPORT)}")
            val remaining = accepted.filter { it.name !in broken }
            rejected += accepted.size - remaining.size
            if (remaining.size == accepted.size) return emptyList<Candidate>().also { rejected += accepted.size }
            accepted = remaining
        }
        return accepted
    }

    private fun dispatcher(candidates: List<Candidate>): String = buildString {
        appendLine("fun main(arguments: Array<String>) {")
        appendLine("    when (arguments[0]) {")
        candidates.forEachIndexed { index, candidate -> appendLine("        \"$index\" -> ${candidate.name}.entry()") }
        appendLine("    }")
        appendLine("}")
    }

    private fun executable(variant: Variant): Path = directory.resolve("${variant.name.lowercase()}.exe")

    private fun <T, R> parallel(items: List<T>, action: (T) -> R): List<R> =
        workers.invokeAll(items.map { Callable { action(it) } }).map { it.get() }

    private companion object {
        const val ENTRY = "main"
        const val MAX_REPORT = 1500
        val ERROR = Regex("""(\w+)\.kt:\d+:\d+: error:""")
    }
}
