package gg.sona.sora.conformance

import java.util.Locale

class TextReport(private val report: Report) {
    fun render(): String = buildString {
        val passed = report.counts.getValue(Status.PASSED)
        appendLine("Kotlin codegen box tests: ${report.options.selection}, ${report.options.level}")
        appendLine(String.format(Locale.ROOT, "Pass rate: %.2f%% (%d of %d applicable tests)", report.passRate, passed, report.applicable))
        appendLine()
        report.counts.forEach { (status, count) -> appendLine(row(count, status.title)) }
        appendLine()
        appendSkipped()
        appendRanking("Kinds of failure", report.families, Int.MAX_VALUE)
        appendRanking("Reasons", report.reasons, REASON_LIMIT)
        val differing = report.results.filter { it.batchedStatus != null && it.batchedStatus != it.outcome.status }
        appendLine("Tests whose result changed when compiled on their own: ${differing.size}")
        differing.forEach { appendLine("  ${it.id}: ${it.batchedStatus?.title} -> ${it.outcome.status.title}") }
    }

    private fun StringBuilder.appendSkipped() {
        val skipped = report.selection.skipped
        appendLine("Skipped before selection: ${skipped.values.sumOf(List<String>::size)} of ${report.selection.discovered} files")
        skipped.entries.sortedByDescending { it.value.size }.forEach { (reason, tests) -> appendLine(row(tests.size, reason)) }
        appendLine("Skipped because the stock compiler rejects the sources: ${report.rejectedByStock.size}")
        report.rejectedByStock.toSortedMap().forEach { (id, error) -> appendLine("  $id: ${error.take(ERROR_LENGTH)}") }
        appendLine()
    }

    private fun StringBuilder.appendRanking(title: String, rankings: List<Ranking>, limit: Int) {
        appendLine("$title: ${rankings.size}")
        rankings.take(limit).forEach { appendLine(row(it.count, "[${it.status.title}] ${it.reason}  e.g. ${it.tests.take(EXAMPLES).joinToString()}")) }
        if (rankings.size > limit) {
            appendLine(row(rankings.drop(limit).sumOf(Ranking::count), "in ${rankings.size - limit} further reasons, listed in report.json"))
        }
        appendLine()
    }

    private fun row(count: Int, text: String): String = "${count.toString().padStart(COUNT_WIDTH)}  $text"

    private companion object {
        const val REASON_LIMIT = 60
        const val EXAMPLES = 3
        const val ERROR_LENGTH = 200
        const val COUNT_WIDTH = 6
    }
}
