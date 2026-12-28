package gg.sona.sora.conformance

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.codegen.UnitPlan
import gg.sona.sora.compiler.Compiler
import java.io.PrintStream
import java.nio.file.Path

object SoraWorker {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val level = OptimizationLevel.valueOf(arguments.single())
        val replies = System.out
        System.setOut(System.err)
        val compiler = Compiler.fromSystemProperties(smallestSplit = java.lang.Long.getLong("sora.smallest.split", UnitPlan.SMALLEST_SPLIT))
        generateSequence(::readlnOrNull).forEach { line -> reply(replies, compile(compiler, checkNotNull(WireFormat.decode(line)), level)) }
    }

    private fun reply(replies: PrintStream, outcome: List<String>) {
        replies.println(WireFormat.encode(outcome))
        replies.flush()
    }

    private fun compile(compiler: Compiler, request: List<String>, level: OptimizationLevel): List<String> = try {
        val (output, entry, checksAssertions, requiresCastChecks) = request
        compiler.compile(
            klibs = request.drop(4).map(Path::of),
            entry = entry,
            output = Path.of(output),
            target = Target.WINDOWS_X64,
            level = level,
            checksAssertions = checksAssertions.toBoolean(),
            checksCasts = level == OptimizationLevel.DEBUG || requiresCastChecks.toBoolean(),
        )
        emptyList<String>() + COMPILED
    } catch (failure: Throwable) {
        listOf(failure.javaClass.simpleName, failure.message.orEmpty(), location(failure))
    }

    private fun location(failure: Throwable): String {
        val frame = failure.stackTrace.firstOrNull { it.className.startsWith("gg.sona.sora") } ?: return ""
        return "${frame.className.substringAfterLast('.')}.${frame.methodName}"
    }

    const val COMPILED = "compiled"
}
