package gg.sona.sora.lower.survey

import gg.sona.sora.mir.IntBuffer

internal class EscapeGraph {
    private val parents = IntBuffer(256)
    private val contents = ArrayList<HashMap<Int, Int>?>()
    private val merging = IntBuffer()

    init {
        node()
    }

    fun node(): Int {
        contents.add(null)
        return parents.add(parents.size)
    }

    fun find(node: Int): Int {
        var root = node
        while (parents[root] != root) root = parents[root]
        var current = node
        while (parents[current] != root) current = parents[current].also { parents[current] = root }
        return root
    }

    fun escapes(node: Int): Boolean = find(node) == find(GLOBAL)

    fun escape(node: Int) = union(node, GLOBAL)

    fun content(node: Int, field: Int): Int {
        val root = find(node)
        if (field == UNKNOWN_FIELD || escapes(root)) return GLOBAL
        val fields = contents[root] ?: HashMap<Int, Int>(4).also { contents[root] = it }
        return fields.getOrPut(field) { node() }
    }

    fun store(node: Int, field: Int, value: Int) = union(content(node, field), value)

    fun fields(node: Int): Map<Int, Int> = contents[find(node)].orEmpty()

    fun union(first: Int, second: Int) {
        val start = merging.size
        push(first, second)
        var next = start
        while (next < merging.size) {
            merge(find(merging[next]), find(merging[next + 1]))
            next += 2
        }
        merging.clear()
    }

    private fun merge(first: Int, second: Int) {
        if (first == second) return
        val global = find(GLOBAL)
        val kept = if (second == global || first != global && contents[first] == null) second else first
        val joined = if (kept == first) second else first
        parents[joined] = kept
        val moved = contents[joined] ?: return
        contents[joined] = null
        val fields = contents[kept]
        when {
            kept == global -> moved.values.forEach { push(it, global) }
            fields == null -> contents[kept] = moved
            else -> for ((field, content) in moved) fields.put(field, content)?.let { push(it, content) }
        }
    }

    private fun push(first: Int, second: Int) {
        merging.add(first)
        merging.add(second)
    }

    companion object {
        const val GLOBAL = 0
        const val UNKNOWN_FIELD = 0
    }
}
