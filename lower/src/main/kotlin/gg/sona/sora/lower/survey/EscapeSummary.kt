package gg.sona.sora.lower.survey

internal class EscapeSummary(private val starts: IntArray, private val edges: IntArray, val size: Int) {
    val result: Int get() = starts.last()

    fun matches(other: EscapeSummary?): Boolean = other != null && starts.contentEquals(other.starts) && edges.contentEquals(other.edges)

    fun apply(graph: EscapeGraph, arguments: IntArray, result: Int): IntArray {
        val nodes = IntArray(size) { NONE }
        nodes[EscapeGraph.GLOBAL] = EscapeGraph.GLOBAL
        for (position in starts.indices) {
            val actual = if (position == arguments.size) result else arguments[position]
            if (starts[position] != NONE) bind(graph, nodes, starts[position], if (actual == NONE) graph.node() else actual)
        }
        for (edge in edges.indices step EDGE_WORDS) {
            bind(graph, nodes, edges[edge + 2], graph.content(nodes[edges[edge]], edges[edge + 1]))
        }
        return nodes
    }

    private fun bind(graph: EscapeGraph, nodes: IntArray, node: Int, actual: Int) {
        if (nodes[node] == NONE) nodes[node] = actual else graph.union(nodes[node], actual)
    }

    companion object {
        const val NONE = -1
        const val EDGE_WORDS = 3

        fun escaping(parameters: Int): EscapeSummary = EscapeSummary(IntArray(parameters + 1), IntArray(0), 1)

        fun empty(parameters: Int): EscapeSummary = EscapeSummary(IntArray(parameters + 1) { NONE }, IntArray(0), 1)
    }
}
