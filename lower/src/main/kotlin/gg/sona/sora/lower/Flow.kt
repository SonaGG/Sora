package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class Flow(private val builder: MirBuilder, private val heap: HeapEmitter) {
    private var variables = IntArray(8)
    private var types = arrayOfNulls<Representation>(8)
    private var count = 0

    var handler: Join? = null

    var isReachable = false
        private set

    fun start() {
        heap.startBlock()
        isReachable = true
    }

    fun stop() {
        isReachable = false
    }

    fun declare(value: Int, representation: Representation): Int {
        if (count == variables.size) {
            variables = variables.copyOf(count * 2)
            types = types.copyOf(count * 2)
        }
        variables[count] = value
        types[count] = representation
        return count++
    }

    fun read(variable: Int): Int = variables[variable]

    fun write(variable: Int, value: Int) {
        variables[variable] = value
    }

    fun join(representation: Representation = Representation.UNIT) = Join(count, representation)

    fun openJoin() = Join(Int.MAX_VALUE, Representation.UNIT)

    fun jump(join: Join, value: Int = NONE) {
        if (!isReachable) return
        join.edges.add(edge(builder.branch(0), value))
        isReachable = false
    }

    fun split(condition: Int): Edge {
        val edge = edge(builder.branch(condition, 0, 0), NONE)
        start()
        builder.retarget(edge.branch, whenTrue = true, heap.block)
        return edge
    }

    fun enterFalse(edge: Edge) {
        start()
        builder.retarget(edge.branch, whenTrue = false, heap.block)
        restore(edge)
    }

    fun place(join: Join): Int {
        val edges = join.edges
        if (edges.isEmpty()) return NONE
        start()
        for (edge in edges) connect(edge)
        restore(edges.first())
        count = minOf(join.variableCount, edges.minOf { it.variables.size })
        for (variable in 0..<count) {
            val representation = checkNotNull(types[variable])
            variables[variable] = merge(edges, representation) { fitting(it.variables[variable], representation) }
        }
        return merge(edges, join.representation, Edge::value)
    }

    fun openLoop(): Loop {
        val edge = edge(builder.branch(0), NONE)
        start()
        builder.retarget(edge.branch, heap.block)
        val phis = IntArray(count) { variable ->
            if (variables[variable] == NONE) return@IntArray NONE
            val phi = builder.phi(checkNotNull(types[variable]).type, 2)
            builder.setIncoming(phi, 0, edge.block, variables[variable])
            variables[variable] = phi
            phi
        }
        return Loop(heap.block, phis)
    }

    fun closeLoop(loop: Loop) {
        val phis = loop.phis.withIndex().filter { it.value != NONE }
        if (!isReachable) {
            phis.forEach { builder.limitIncoming(it.value, 1) }
            return
        }
        builder.branch(loop.header)
        phis.forEach { (variable, phi) -> builder.setIncoming(phi, 1, heap.block, variables[variable]) }
        isReachable = false
    }

    fun call(callee: Int, returnType: MirType, vararg arguments: Int): Int {
        val target = handler ?: return builder.call(callee, returnType, *arguments)
        return unwinding(target, builder.invoke(callee, returnType, *arguments))
    }

    fun callIndirect(callee: Int, returnType: MirType, vararg arguments: Int): Int {
        val target = handler ?: return builder.callIndirect(callee, returnType, *arguments)
        return unwinding(target, builder.invokeIndirect(callee, returnType, *arguments))
    }

    private fun unwinding(target: Join, invoke: Int): Int {
        target.edges.add(Edge(invoke, heap.block, variables.copyOf(count), NONE, isUnwind = true))
        start()
        builder.retargetInvoke(invoke, isUnwind = false, heap.block)
        return invoke
    }

    fun fail(thrower: Int, vararg arguments: Int) {
        call(thrower, MirType.VOID, *arguments)
        builder.unreachable()
        stop()
    }

    private fun connect(edge: Edge) {
        if (edge.isUnwind) builder.retargetInvoke(edge.branch, isUnwind = true, heap.block) else builder.retarget(edge.branch, heap.block)
    }

    private fun edge(branch: Int, value: Int) = Edge(branch, heap.block, variables.copyOf(count), value)

    private fun restore(edge: Edge) {
        count = edge.variables.size
        edge.variables.copyInto(variables)
    }

    private fun fitting(value: Int, representation: Representation): Int =
        if (value != NONE && builder.type(value) == representation.type) value else NONE

    private inline fun merge(edges: List<Edge>, representation: Representation, value: (Edge) -> Int): Int {
        val first = value(edges.first())
        if (edges.all { value(it) == first }) return first
        if (edges.any { value(it) == NONE }) return NONE
        val phi = builder.phi(representation.type, edges.size)
        edges.forEachIndexed { index, edge -> builder.setIncoming(phi, index, edge.block, value(edge)) }
        return phi
    }

    companion object {
        const val NONE = -1
    }
}
