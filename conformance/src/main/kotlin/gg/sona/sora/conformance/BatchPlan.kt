package gg.sona.sora.conformance

class BatchPlan(private val size: Int) {
    fun split(tests: List<PreparedTest>): List<List<PreparedTest>> {
        val (isolated, shared) = tests.partition(PreparedTest::needsIsolation)
        val groups = shared.groupBy { test -> Triple(test.arguments, test.modules.size > 1, test.modules.any { it.friends.isNotEmpty() }) }
        return groups.values.flatMap { it.chunked(size) } + isolated.map(::listOf)
    }
}
