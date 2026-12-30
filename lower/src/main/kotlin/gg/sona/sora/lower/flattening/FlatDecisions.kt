package gg.sona.sora.lower.flattening

import gg.sona.sora.mir.IntBuffer

internal class FlatDecisions(private val nodes: FlatNodes, private val fields: Map<Int, FieldPlan>, private val results: Map<Int, ResultPlan>) {
    fun run() {
        do {
            nodes.spread()
            nodes.reach()
        } while (reject(::isCostly) || reject(::isUseless))
    }

    private fun reject(isBad: (Any) -> Boolean): Boolean {
        val rejected = (fields.values.filter { !nodes.isKept(it.node) && isBad(it) }.map { it.node }) + results.values.filter { !nodes.isKept(it.node) && isBad(it) }.map { it.node }
        rejected.forEach(nodes::keep)
        return rejected.isNotEmpty()
    }

    private fun isCostly(plan: Any): Boolean = when (plan) {
        is FieldPlan -> any(plan.loads, nodes::isBoxed)
        is ResultPlan -> (plan.returnsUnknown || any(plan.returned, nodes::isStale)) && any(plan.calls, nodes::isBoxed)
        else -> false
    }

    private fun isUseless(plan: Any): Boolean = when (plan) {
        is FieldPlan -> !any(plan.stored, nodes::isUseful)
        is ResultPlan -> !any(plan.returned, nodes::isUseful) || !any(plan.calls) { !nodes.isBoxed(it) }
        else -> false
    }

    private inline fun any(all: IntBuffer, matches: (Int) -> Boolean): Boolean = (0..<all.size).any { matches(all[it]) }
}
