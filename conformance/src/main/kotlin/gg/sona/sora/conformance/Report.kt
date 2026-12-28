package gg.sona.sora.conformance

class Report(val selection: Selection, val options: Options, val rejectedByStock: Map<String, String>, val results: List<TestResult>) {
    val counts: Map<Status, Int> = Status.entries.associateWith { status -> results.count { it.outcome.status == status } }
    val applicable: Int get() = results.size
    val passRate: Double get() = if (results.isEmpty()) 0.0 else counts.getValue(Status.PASSED) * 100.0 / results.size
    val reasons: List<Ranking> = rank { it.reason }
    val families: List<Ranking> = rank { Family.of(it.outcome.status, it.reason) }

    private fun rank(name: (TestResult) -> String): List<Ranking> =
        results.filter { it.outcome.status != Status.PASSED }.groupBy { it.outcome.status to name(it) }
            .map { (key, tests) -> Ranking(key.first, key.second, tests.map(TestResult::id)) }
            .sortedWith(compareByDescending(Ranking::count).thenBy(Ranking::reason))
}
