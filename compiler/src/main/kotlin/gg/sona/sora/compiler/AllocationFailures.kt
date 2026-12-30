package gg.sona.sora.compiler

import gg.sona.sora.codegen.CodegenException
import gg.sona.sora.lower.AllocationReport
import gg.sona.sora.lower.AllocationSite
import gg.sona.sora.lower.CreatedType
import gg.sona.sora.lower.RejectedProgramException
import gg.sona.sora.lower.SourceFrame

internal object AllocationFailures {
    private const val REPORT = "sora-allocation"
    private const val SEPARATOR = '\t'
    private const val HEADER = 3
    private const val FRAME = 4

    inline fun <T> guard(report: AllocationReport?, compile: () -> T): T = try {
        compile().also { report?.failure()?.let { throw it } }
    } catch (failure: CodegenException) {
        throw report?.let { explain(it, failure) } ?: failure
    }

    fun explain(report: AllocationReport, failure: CodegenException): RejectedProgramException? {
        val lines = failure.message.orEmpty().lines().filter { it.startsWith("$REPORT$SEPARATOR") }
        return report.failure(lines.map { site(report, it.split(SEPARATOR)) })
    }

    private fun site(report: AllocationReport, words: List<String>): AllocationSite {
        val frames = words.drop(HEADER).chunked(FRAME) { (name, file, line, column) -> SourceFrame(name, file, line.toInt(), column.toInt()) }
        return report.site(words[1], "creates ${CreatedType.describe(words[2])}", frames)
    }
}
