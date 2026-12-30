package gg.sona.sora.lower.survey

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class FunctionEscapes(private val function: MirFunction, private val isAllocator: (Int) -> Boolean) {
    val graph = EscapeGraph()
    private val nodes = IntArray(function.heads.size) { if (isReference(function.type(it))) graph.node() else EscapeSummary.NONE }
    private val returned = if (function.returnType == MirType.REF) graph.node() else EscapeSummary.NONE

    val starts: IntArray get() = IntArray(function.parameterTypes.size + 1) { if (it == function.parameterTypes.size) returned else nodes[it] }

    fun nodeOf(value: Int): Int = if (value == MirFunction.NO_VALUE) EscapeSummary.NONE else nodes[value]

    fun members(): Map<Int, List<Int>> = nodes.indices.filter { nodes[it] != EscapeSummary.NONE }.groupBy { graph.find(nodes[it]) }

    fun follow(enter: (call: Int, arguments: IntArray, result: Int) -> Unit) {
        for (instruction in nodes.indices) follow(instruction, enter)
    }

    private fun follow(instruction: Int, enter: (Int, IntArray, Int) -> Unit) {
        val node = nodes[instruction]
        val first = function.first[instruction]
        when (function.op(instruction)) {
            MirOp.PARAM, MirOp.NULL, MirOp.CONST, MirOp.ICMP -> Unit
            MirOp.PHI -> if (node != EscapeSummary.NONE) function.forEachOperand(instruction) { join(node, it) }
            MirOp.SELECT -> if (node != EscapeSummary.NONE) {
                join(node, function.second[instruction])
                join(node, function.third[instruction])
            }
            MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN, MirOp.OFFSET, MirOp.INDEX -> if (node != EscapeSummary.NONE) join(node, first)
            MirOp.LOAD -> if (node != EscapeSummary.NONE) graph.union(node, contentAt(first))
            MirOp.STORE -> store(first, function.second[instruction])
            MirOp.ATOMIC_EXCHANGE -> exchange(first, function.second[instruction], node)
            MirOp.COMPARE_EXCHANGE -> exchange(first, function.third[instruction], node)
            MirOp.RET -> if (returned != EscapeSummary.NONE && first != MirFunction.NO_VALUE) join(returned, first)
            MirOp.CALL, MirOp.INVOKE -> if (!isAllocator(first)) {
                enter(instruction, IntArray(function.third[instruction]) { nodeOf(function.extra[function.second[instruction] + it]) }, node)
            }
            else -> {
                if (node != EscapeSummary.NONE) graph.escape(node)
                function.forEachOperand(instruction) { if (nodeOf(it) != EscapeSummary.NONE) graph.escape(nodeOf(it)) }
            }
        }
    }

    private fun join(node: Int, value: Int) = graph.union(node, nodeOf(value).let { if (it == EscapeSummary.NONE) EscapeGraph.GLOBAL else it })

    private fun store(address: Int, value: Int) {
        if (isReference(function.type(value))) graph.union(contentAt(address), nodes[value])
    }

    private fun exchange(address: Int, value: Int, result: Int) {
        store(address, value)
        if (result != EscapeSummary.NONE) graph.union(contentAt(address), result)
    }

    private fun contentAt(address: Int): Int {
        val node = nodes[address]
        return if (node == EscapeSummary.NONE) EscapeGraph.GLOBAL else graph.content(node, fieldAt(function, address))
    }

    companion object {
        fun fieldAt(function: MirFunction, address: Int): Int = when (function.op(address)) {
            MirOp.OFFSET -> function.third[address]
            MirOp.INDEX -> function.first[address].let { if (function.op(it) == MirOp.OFFSET) function.third[it] else EscapeGraph.UNKNOWN_FIELD }
            else -> EscapeGraph.UNKNOWN_FIELD
        }

        fun isReference(type: MirType): Boolean = type == MirType.REF || type == MirType.NARROW
    }
}
