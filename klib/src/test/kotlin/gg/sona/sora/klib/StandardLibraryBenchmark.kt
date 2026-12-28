package gg.sona.sora.klib

import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.measureTime

internal class StandardLibraryBenchmark(private val path: Path) {
    private val decoder = IrDecoder()

    fun run() {
        val indexTimes = List(ROUNDS) { measureTime { Klib.open(path).use { KlibIndex.build(it.ir!!) } } }
        Klib.open(path).use { klib ->
            val components = listOfNotNull(klib.ir, klib.inlinableFunctions)
            val references = components.flatMap { KlibVerifier(KlibStatistics()).verify(it, isInlinable = it === klib.inlinableFunctions) }.toTypedArray()
            val times = List(ROUNDS) { measureTime { decode(components, references) } }
            val declarations = components.sumOf { it.files().sumOf(IrFile::declarationCount) }
            val bytes = components.sumOf { it.byteSize } - UNDECODED.sumOf { klib.content(it)?.byteSize() ?: 0 }
            println("Open and index stdlib: first ${indexTimes.first()}, best ${indexTimes.min()}")
            report("Full stdlib decode, first round", times.first(), bytes, declarations, references.size)
            report("Full stdlib decode, best of $ROUNDS", times.min(), bytes, declarations, references.size)
        }
    }

    private fun decode(components: List<IrComponent>, references: Array<BodyReference>) {
        for (component in components) for (file in component.files()) decodeTables(file)
        for (reference in references) {
            decoder.tree.clear()
            if (reference.isExpression) {
                reference.file.expressionBody(reference.body, reference.parentStart, decoder)
            } else {
                reference.file.statementBody(reference.body, reference.parentStart, decoder)
            }
        }
    }

    private fun decodeTables(file: IrFile) {
        decoder.tree.clear()
        file.header(decoder)
        for (position in 0..<file.declarationCount) file.declaration(position, decoder)
        for (type in 0..<file.typeCount) file.type(type, decoder)
        for (signature in 0..<file.signatureCount) file.signature(signature, decoder)
        for (string in 0..<file.stringCount) file.string(string)
    }

    private fun report(title: String, time: Duration, bytes: Long, declarations: Int, bodies: Int) {
        val seconds = time.inWholeNanoseconds / 1e9
        val megabytes = bytes / 1e6
        println(
            "$title: $time, ${(megabytes / seconds).toInt()} MB/s, ${(declarations / seconds).toInt()} top-level declarations/s, " +
                "${(bodies / seconds).toInt()} bodies/s",
        )
    }

    private fun IrComponent.files(): List<IrFile> = List(fileCount, ::file)

    private companion object {
        const val ROUNDS = 30
        val UNDECODED = listOf("ir", "ir_inlinable_functions").flatMap { listOf("$it/debugInfo.knd", "$it/fileEntries.knf") }
    }
}
