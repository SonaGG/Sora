package gg.sona.sora.lower.flattening

internal class FieldNesting(private val plans: MutableMap<Int, FieldPlan>) {
    fun limit() {
        do {
            val excluded = plans.filter { (_, plan) -> leavesOf(plan.content, 0) > MOST_LEAVES || !plan.isStable && !fitsWord(plan.content) }.keys
            plans.keys.removeAll(excluded)
        } while (excluded.isNotEmpty())
    }

    private fun fitsWord(content: FlatContent): Boolean =
        content.shape.all.none { it.number in plans } && FlatLayouts.fitsWord(content.shape.all.map { it.representation })

    private fun leavesOf(content: FlatContent, depth: Int): Int =
        if (depth > MOST_LEAVES) MOST_LEAVES + 1 else content.shape.all.sumOf { slot -> plans[slot.number]?.let { leavesOf(it.content, depth + 1) } ?: 1 }

    private companion object {
        const val MOST_LEAVES = 4
    }
}
