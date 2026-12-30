package gg.sona.sora.compiler

import gg.sona.sora.codegen.CodegenException
import gg.sona.sora.lower.AllocationReport
import gg.sona.sora.lower.CreatedType
import gg.sona.sora.lower.ForbiddenAllocationException
import gg.sona.sora.lower.SourceFrame

internal object AllocationFailures {
    private const val REPORT = "sora-allocation"
    private const val SEPARATOR = '\t'
    private const val HEADER = 3
    private const val FRAME = 4

    inline fun <T> guard(report: AllocationReport?, compile: () -> T): T = try {
        compile()
    } catch (failure: CodegenException) {
        throw report?.let { explain(it, failure) } ?: failure
    }

    fun explain(report: AllocationReport, failure: CodegenException): ForbiddenAllocationException? {
        val lines = failure.message.orEmpty().lines().filter { it.startsWith("$REPORT$SEPARATOR") }
        if (lines.isEmpty()) return null
        return ForbiddenAllocationException(lines.map { describe(report, it.split(SEPARATOR)) }.toSet())
    }

    private fun describe(report: AllocationReport, words: List<String>): String {
        val frames = words.drop(HEADER).chunked(FRAME) { (name, file, line, column) -> SourceFrame(name, file, line.toInt(), column.toInt()) }
        return report.describe(words[1], "creates ${CreatedType.describe(words[2])}", frames)
    }
}
