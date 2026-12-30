package gg.sona.sora.lower.survey

import gg.sona.sora.mir.IntBuffer

internal class SummaryBuilder(private val graph: EscapeGraph) {
    private val numbers = HashMap<Int, Int>()
    private val order = IntBuffer()
    private val depths = IntBuffer()

    private var isCut = false

    fun build(starts: IntArray): EscapeSummary {
        while (true) {
            isCut = false
            val summary = attempt(starts)
            if (!isCut) return summary
            numbers.clear()
            order.clear()
            depths.clear()
        }
    }

    private fun attempt(starts: IntArray): EscapeSummary {
        number(EscapeGraph.GLOBAL, 0)
        val first = IntArray(starts.size) { if (starts[it] == EscapeSummary.NONE) EscapeSummary.NONE else number(starts[it], 0) }
        val edges = IntBuffer()
        var next = 1
        while (next < order.size) {
            for ((field, content) in graph.fields(order[next]).toSortedMap()) {
                edges.add(next)
                edges.add(field)
                edges.add(number(content, depths[next] + 1))
            }
            next++
        }
        return EscapeSummary(first, edges.copy().array(), order.size)
    }

    fun numberOf(node: Int): Int = numbers[graph.find(node)] ?: EscapeSummary.NONE

    private fun number(node: Int, depth: Int): Int {
        val root = graph.find(node)
        numbers[root]?.let { return it }
        if (depth > DEEPEST || order.size >= LARGEST) {
            graph.escape(root)
            isCut = true
            return EscapeGraph.GLOBAL
        }
        depths.add(depth)
        return order.add(root).also { numbers[root] = it }
    }

    private companion object {
        const val DEEPEST = 5
        const val LARGEST = 96
    }
}
