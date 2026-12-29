package gg.sona.sora.fuzz

import gg.sona.sora.conformance.StockCompiler
import gg.sona.sora.fuzz.generate.Preamble
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.writeText

class Toolchain(private val directory: Path, private val home: Path) : AutoCloseable {
    private val stock = StockCompiler(home)
    private val idle = ConcurrentLinkedQueue<CompilerProcess>()
    private val started = ConcurrentLinkedQueue<CompilerProcess>()
    private val count = AtomicInteger()
    private val libraries by lazy { home.resolve("klib/platform/mingw_x64").listDirectoryEntries().plusElement(home.resolve("klib/common/stdlib")) }

    fun library(sources: List<Path>, output: Path): String? {
        val annotations = output.resolveSibling("annotations.kt")
        annotations.writeText(Preamble.annotations)
        return stock.compile(listOf("-p", "library", "-nowarn", "-o", output.toString()) + OPTIONS + sources.plusElement(annotations).map(Path::toString))
    }

    fun stock(library: Path, entry: String, output: Path): String? =
        stock.compile(listOf("-nowarn", "-Xinclude=$library", "-e", entry, "-o", output.toString()))

    fun sora(variant: Variant, library: Path, entry: String, output: Path): String? {
        val compiler = idle.poll() ?: CompilerProcess(directory.resolve("compiler-${count.incrementAndGet()}.log")).also(started::add)
        try {
            val name = "${entry.substringBeforeLast('.', "")}/${entry.substringAfterLast('.')}"
            return compiler.compile(listOf(variant.name, name, output.toString(), library.toString()) + libraries.map(Path::toString))
        } finally {
            idle.add(compiler)
        }
    }

    override fun close() = started.forEach(CompilerProcess::close)

    private companion object {
        val OPTIONS = listOf(
            "kotlin.ExperimentalStdlibApi", "kotlin.ExperimentalUnsignedTypes", "kotlinx.cinterop.ExperimentalForeignApi",
            "kotlin.native.runtime.NativeRuntimeApi", "kotlin.experimental.ExperimentalNativeApi", "kotlin.concurrent.atomics.ExperimentalAtomicApi",
        ).map { "-opt-in=$it" }
    }
}
