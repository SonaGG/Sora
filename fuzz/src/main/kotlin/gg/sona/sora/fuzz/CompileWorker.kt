package gg.sona.sora.fuzz

import gg.sona.sora.codegen.Target
import gg.sona.sora.compiler.Compiler
import gg.sona.sora.conformance.WireFormat
import java.nio.file.Path

object CompileWorker {
    const val COMPILED = "compiled"

    @JvmStatic
    fun main(arguments: Array<String>) {
        val replies = System.out
        System.setOut(System.err)
        val compiler = Compiler.fromSystemProperties()
        val splitting = Compiler.fromSystemProperties(smallestSplit = 0)
        generateSequence(::readlnOrNull).forEach { line ->
            val request = checkNotNull(WireFormat.decode(line))
            replies.println(WireFormat.encode(listOf(compile(request) { if (it.splits) splitting else compiler })))
            replies.flush()
        }
    }

    private fun compile(request: List<String>, compilers: (Variant) -> Compiler): String = try {
        val (name, entry, output) = request
        val variant = Variant.valueOf(name)
        compilers(variant).compile(
            request.drop(3).map(Path::of), entry, Path.of(output), Target.WINDOWS_X64, variant.level, collectsAlways = variant.collectsAlways,
        )
        COMPILED
    } catch (failure: Throwable) {
        failure.stackTraceToString().take(MAX_FAILURE)
    }

    private const val MAX_FAILURE = 3000
}
