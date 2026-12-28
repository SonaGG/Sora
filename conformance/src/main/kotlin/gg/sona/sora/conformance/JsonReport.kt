package gg.sona.sora.conformance

class JsonReport(private val report: Report) {
    fun render(): String = JsonWriter.write(
        mapOf(
            "selection" to report.options.selection,
            "level" to report.options.level,
            "discovered" to report.selection.discovered,
            "applicable" to report.applicable,
            "passRate" to report.passRate,
            "counts" to report.counts.mapKeys { it.key.name },
            "skipped" to report.selection.skipped,
            "rejectedByStock" to report.rejectedByStock,
            "families" to report.families.map(::ranking),
            "reasons" to report.reasons.map(::ranking),
            "tests" to report.results.map(::test),
        ),
    )

    private fun ranking(ranking: Ranking): Map<String, Any> =
        mapOf("status" to ranking.status.name, "reason" to ranking.reason, "count" to ranking.count, "tests" to ranking.tests)

    private fun test(result: TestResult): Map<String, Any?> = mapOf(
        "id" to result.id,
        "status" to result.outcome.status.name,
        "reason" to result.reason,
        "detail" to result.outcome.detail,
        "compiledAlone" to result.isAlone,
        "statusInBatch" to result.batchedStatus?.name,
    )
}
