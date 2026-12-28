package gg.sona.sora.lower

internal object IdRanges {
    fun of(sortedIds: List<Int>): List<IntRange> = buildList {
        for (id in sortedIds) {
            val last = lastOrNull()
            if (last != null && last.last == id - 1) this[lastIndex] = last.first..id else add(id..id)
        }
    }
}
