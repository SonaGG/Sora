package gg.sona.sora.lower

import gg.sona.sora.mir.IntBuffer

internal class FlowGraph(private val contexts: Contexts, private val leave: (holder: Int) -> Unit, private val visit: (site: Int) -> Unit) {
    private val types = ArrayList<TypeSet>()
    private val states = IntBuffer()
    private val edges = IntBuffer()
    private val targets = IntBuffer()
    private val nexts = IntBuffer()
    private val pending = ArrayDeque<Int>()
    private val exact = PairTable()
    private val bounds = HashMap<Int, TypeSet>()

    var leaks: Leaks? = null

    val borrowed by lazy(LazyThreadSafetyMode.NONE) { fixed(TypeSet.UNKNOWN, acceptsNull = true) }

    val unknown = fixed(TypeSet.UNKNOWN, acceptsNull = true)
    val nothing = fixed(TypeSet.EMPTY, acceptsNull = true)

    fun node(): Int = create(TypeSet.EMPTY, 0)

    fun known(type: Int, acceptsNull: Boolean): Int =
        create(TypeSet.EMPTY, if (acceptsNull) BOUNDED else BOUNDED or NEVER_NULL).also { bounds[it] = TypeSet.of(type) }

    fun nodeOf(type: Int): Int {
        val known = exact[0, type]
        if (known != PairTable.NONE) return known
        return fixed(TypeSet.of(type, contexts.isContext(type)), acceptsNull = false).also { exact[0, type] = it }
    }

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
        if (states[node] and BOUNDED == 0) return merge(node, added, acceptsNull)
        merge(node, if (added.isUnknown) bounds.getValue(node) else added, acceptsNull && states[node] and NEVER_NULL == 0)
    }

    private fun merge(node: Int, added: TypeSet, acceptsNull: Boolean) {
        val old = types[node]
        val merged = old.join(added, contexts)
        val state = if (acceptsNull) states[node] or ACCEPTS_NULL else states[node]
        if (merged.isUnknown && leaks != null && node != borrowed) leaks?.run {
            for (set in listOf(old, added)) for (type in set.toList()) add(contexts.typeOf(type))
        }
        if (merged !== old || state != states[node]) {
            types[node] = merged
            states[node] = state or QUEUED
            if (state and QUEUED == 0) pending.addLast(node)
        }
        if (added.hasContexts) release(added, merged)
        if (old.hasContexts && merged !== old) release(old, merged)
    }

    private fun release(from: TypeSet, kept: TypeSet) {
        for (index in 0..<from.size) if (contexts.isContext(from[index]) && from[index] !in kept) leave(from[index])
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
        const val BOUNDED = 8
        const val NEVER_NULL = 16
    }
}
