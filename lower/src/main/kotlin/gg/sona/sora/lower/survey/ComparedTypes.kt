package gg.sona.sora.lower.survey

import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.ProgramLowering

internal class ComparedTypes {
    private val comparisons = ArrayList<List<Declaration?>>()
    private val inheriting = HashMap<Declaration, Set<Int>>()

    fun add(types: List<Declaration?>): Int {
        comparisons.add(types)
        return comparisons.size
    }

    fun restrict(program: ProgramLowering, comparison: Int, types: Set<Int>): Set<Int> {
        val declared = comparisons.getOrNull(comparison - 1)?.filterNotNull() ?: return types
        return declared.fold(types) { left, type ->
            if (type.name == ANY) left else left.intersect(inheriting.getOrPut(type) { program.dispatch.inheriting(type).mapTo(HashSet()) { it.typeInfo } })
        }
    }

    private companion object {
        const val ANY = "kotlin/Any"
    }
}
