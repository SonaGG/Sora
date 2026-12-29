package gg.sona.sora.codegen

internal class GroupPacking(private val largestUnit: Int) {
    private val units = ArrayList<List<UnitGroup>>()

    fun pack(groups: List<UnitGroup>): List<List<UnitGroup>> {
        if (groups.isNotEmpty()) divide(groups)
        return units
    }

    private fun divide(groups: List<UnitGroup>) {
        val weight = groups.sumOf { it.weight.toLong() }
        if (weight <= largestUnit || groups.size == 1) {
            units.add(groups)
            return
        }
        val boundary = boundary(groups, weight)
        divide(groups.subList(0, boundary))
        divide(groups.subList(boundary, groups.size))
    }

    private fun boundary(groups: List<UnitGroup>, weight: Long): Int {
        var best = 0
        var bestRank = Long.MAX_VALUE
        var before = groups.first().weight.toLong()
        for (index in 1..<groups.size) {
            val rank = StableHash.rank(groups[index].key)
            val isCentral = before * SHARE >= weight && (weight - before) * SHARE >= weight
            if (isCentral && rank < bestRank) {
                best = index
                bestRank = rank
            }
            before += groups[index].weight
        }
        return if (best != 0) best else middle(groups, weight)
    }

    private fun middle(groups: List<UnitGroup>, weight: Long): Int {
        var before = 0L
        for (index in 0..<groups.lastIndex) {
            before += groups[index].weight
            if (before * 2 >= weight) return if (index > 0 && before * SHARE > weight * (SHARE - 1)) index else index + 1
        }
        return groups.lastIndex
    }

    private companion object {
        const val SHARE = 3
    }
}
