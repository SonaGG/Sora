package gg.sona.sora.lower

import gg.sona.sora.mir.IntBuffer

internal class FlowGraph(private val contexts: Contexts, private val leave: (holder: Int) -> Unit, private val visit: (site: Int) -> Unit) {
    private val types = ArrayList<TypeSet>()
    private val states = IntBuffer()
    private val edges = IntBuffer()
    private val targets = IntBuffer()
    private val nexts = IntBuffer()
    private val pending = ArrayDeque<Int>()
    private val exact = HashMap<Int, Int>()

    val unknown = fixed(TypeSet.UNKNOWN, acceptsNull = true)
    val nothing = fixed(TypeSet.EMPTY, acceptsNull = true)

    fun node(): Int = create(TypeSet.EMPTY, 0)

    fun nodeOf(type: Int): Int = exact.getOrPut(type) { fixed(TypeSet.of(type), acceptsNull = false) }

    fun types(node: Int): TypeSet = types[node]

    fun acceptsNull(node: Int): Boolean = states[node] and ACCEPTS_NULL != 0

    fun connect(source: Int, target: Int) {
        if (source == target) return
        link(source, target)
        add(target, types[source], acceptsNull(source))
    }

    fun watch(source: Int, site: Int) {
        link(source, site.inv())
        if (!types[source].isEmpty || acceptsNull(source)) visit(site)
    }

    fun run() {
        while (pending.isNotEmpty()) {
            val node = pending.removeFirst()
            states[node] = states[node] and QUEUED.inv()
            var edge = edges[node]
            while (edge != NONE) {
                val target = targets[edge]
                if (target < 0) visit(target.inv()) else add(target, types[node], acceptsNull(node))
                edge = nexts[edge]
            }
        }
    }

    private fun fixed(set: TypeSet, acceptsNull: Boolean): Int = create(set, if (acceptsNull) FIXED or ACCEPTS_NULL else FIXED)

    private fun create(set: TypeSet, state: Int): Int {
        types.add(set)
        states.add(state)
        return edges.add(NONE)
    }

    private fun add(node: Int, added: TypeSet, acceptsNull: Boolean) {
        val leaving = ArrayList<Int>(0)
        val merged = types[node].join(added, contexts, leaving::add)
        val state = if (acceptsNull) states[node] or ACCEPTS_NULL else states[node]
        if (merged !== types[node] || state != states[node]) {
            types[node] = merged
            states[node] = state or QUEUED
            if (state and QUEUED == 0) pending.addLast(node)
        }
        leaving.forEach(leave)
    }

    private fun link(source: Int, target: Int) {
        if (states[source] and FIXED != 0) return
        targets.add(target)
        edges[source] = nexts.add(edges[source])
    }

    private companion object {
        const val NONE = -1
        const val ACCEPTS_NULL = 1
        const val QUEUED = 2
        const val FIXED = 4
    }
}
