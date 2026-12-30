package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class Flow(private val builder: MirBuilder, private val heap: HeapEmitter) {
    private val tuples = heap.tuples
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
        val phis = ArrayList<LoopPhi>()
        for (variable in 0..<count) {
            if (variables[variable] == NONE) continue
            val leaves = checkNotNull(types[variable]).leaves
            val parts = tuples.parts(variables[variable])
            val merged = IntArray(leaves.size) { part ->
                val phi = builder.phi(leaves[part].type, 2)
                builder.setIncoming(phi, 0, edge.block, parts[part])
                phis.add(LoopPhi(variable, part, phi))
                phi
            }
            variables[variable] = if (tuples.isTuple(variables[variable])) tuples.create(merged) else merged.single()
        }
        return Loop(heap.block, phis)
    }

    fun closeLoop(loop: Loop) {
        if (!isReachable) {
            loop.phis.forEach { builder.limitIncoming(it.phi, 1) }
            return
        }
        builder.branch(loop.header)
        loop.phis.forEach { builder.setIncoming(it.phi, 1, heap.block, tuples.parts(variables[it.variable])[it.part]) }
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

    fun call(callee: Int, signature: Signature, arguments: IntArray): Int {
        val value = call(callee, signature.result.type, *tuples.spread(arguments))
        return if (signature.result.isTuple) tuples.receive(value, signature.result) else value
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
        if (value != NONE && tuples.fits(value, representation)) value else NONE

    private inline fun merge(edges: List<Edge>, representation: Representation, value: (Edge) -> Int): Int {
        val first = value(edges.first())
        if (edges.all { value(it) == first }) return first
        if (edges.any { value(it) == NONE }) return NONE
        if (!representation.isTuple) return phi(edges, representation) { value(it) }
        return tuples.create(IntArray(representation.parts.size) { part -> phi(edges, representation.parts[part]) { tuples.parts(value(it))[part] } })
    }

    private inline fun phi(edges: List<Edge>, representation: Representation, value: (Edge) -> Int): Int {
        val phi = builder.phi(representation.type, edges.size)
        edges.forEachIndexed { index, edge -> builder.setIncoming(phi, index, edge.block, value(edge)) }
        return phi
    }

    companion object {
        const val NONE = -1
    }
}
