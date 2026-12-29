package gg.sona.sora.fuzz

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

class Comparison(private val toolchain: Toolchain, private val directory: Path, private val variants: List<Variant>) {
    fun compare(sources: ProgramSources): Boolean {
        val entry = sources.entry
        directory.createDirectories()
        val library = directory.resolve("program.klib")
        toolchain.library(sources.files, library)?.let { return report("frontend", it) }
        val reference = directory.resolve("stock.exe")
        toolchain.stock(library, entry, reference)?.let { return report("stock", it) }
        val expected = Executor.run(reference)
        directory.resolve("stock.txt").writeText(expected.output)
        println("stock: ${expected.describe()}")
        return variants.map { compare(it, library, entry, expected) }.all { it }
    }

    private fun compare(variant: Variant, library: Path, entry: String, expected: Execution): Boolean {
        val executable = directory.resolve("${variant.name.lowercase()}.exe")
        toolchain.sora(variant, library, entry, executable)?.let { return report(variant.name, it) }
        val actual = Executor.run(executable)
        if (actual != expected) return report(variant.name, actual.describe())
        println("$variant: same")
        return true
    }

    private fun report(name: String, text: String): Boolean = false.also { println("$name: ${text.take(MAX_REPORT)}") }

    private companion object {
        const val MAX_REPORT = 1500
    }
}
