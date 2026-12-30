package gg.sona.sora.lower.flattening

import gg.sona.sora.mir.IntBuffer

internal class FlatNodes {
    private val known = HashMap<Long, Int>()
    private val states = IntBuffer()
    private val suppliers = NodeLinks()
    private val users = NodeLinks()
    private val kinds = ArrayList<NodeKind>()
    private val places = HashMap<Int, Int>()
    private val pending = ArrayDeque<Int>()

    val count: Int get() = kinds.size

    operator fun get(function: Int, value: Int): Int = known[key(function, value)] ?: NONE

    fun place(): Int = create(NodeKind.PLACE)

    fun add(function: Int, value: Int, kind: NodeKind): Int = create(kind).also { known[key(function, value)] = it }

    fun kind(node: Int): NodeKind = kinds[node]

    fun isKept(node: Int): Boolean = states[node] and KEPT != 0

    fun isBoxed(node: Int): Boolean = states[node] and BOXED != 0

    fun isUseful(node: Int): Boolean = states[node] and USEFUL != 0

    fun isStale(node: Int): Boolean = states[node] and (STALE or MIXED) != 0

    fun link(user: Int, value: Int) {
        suppliers.link(user, value)
        users.link(value, user)
    }

    fun tell(place: Int, value: Int) = users.link(place, value)

    fun mix(node: Int) {
        states[node] = states[node] or MIXED
    }

    fun keep(node: Int) = demand(node, KEPT or BOXED)

    fun box(node: Int) = demand(node, BOXED)

    fun spread() {
        while (pending.isNotEmpty()) {
            val node = pending.removeLast()
            val bits = states[node] and (KEPT or BOXED)
            suppliers.forEach(node) { demand(it, bits) }
        }
    }

    fun place(node: Int, place: Int) {
        places[node] = place
    }

    private fun isVirtual(node: Int): Boolean = !isKept(places.getValue(node))

    fun reach() {
        for (node in 0..<count) {
            val initial = when (kinds[node]) {
                NodeKind.CREATED -> if (isKept(node)) STALE else USEFUL
                NodeKind.LOADED -> if (isVirtual(node)) USEFUL or STALE else STALE
                NodeKind.CALLED -> if (isVirtual(node)) USEFUL else STALE
                NodeKind.RECEIVED -> STALE
                NodeKind.MERGED, NodeKind.PLACE -> 0
            }
            states[node] = states[node] and (USEFUL or STALE).inv() or initial
        }
        for (node in 0..<count) if (states[node] and (USEFUL or STALE or MIXED) != 0) pending.addLast(node)
        while (pending.isNotEmpty()) {
            val node = pending.removeLast()
            users.forEach(node) { inform(it, states[node]) }
        }
    }

    private fun inform(user: Int, supplied: Int) {
        val old = states[user]
        var state = old
        if (kinds[user] != NodeKind.PLACE && old and BOXED == 0) state = state or (supplied and USEFUL)
        if (kinds[user] != NodeKind.RECEIVED && supplied and (STALE or MIXED) != 0) state = state or STALE
        if (state == old) return
        states[user] = state
        pending.addLast(user)
    }

    private fun demand(node: Int, bits: Int) {
        val old = states[node]
        if (old or bits == old) return
        states[node] = old or bits
        pending.addLast(node)
    }

    private fun create(kind: NodeKind): Int {
        suppliers.addNode()
        users.addNode()
        states.add(0)
        kinds.add(kind)
        return kinds.lastIndex
    }

    private fun key(function: Int, value: Int): Long = function.toLong() shl Int.SIZE_BITS or value.toLong()

    companion object {
        const val NONE = -1
        private const val KEPT = 1
        private const val BOXED = 2
        private const val USEFUL = 4
        private const val STALE = 8
        private const val MIXED = 16
    }
}
