package gg.sona.sora.lower.survey

import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class LoopCarry(private val function: MirFunction, private val escapes: FunctionEscapes) {
    private val flow = ControlFlow(function)
    private val withoutDefinition = HashMap<Int, BooleanArray>()
    private val cycles = HashMap<Pair<Int, Int>, Boolean>()
    private val members by lazy(LazyThreadSafetyMode.NONE, escapes::members)
    private val holders by lazy(LazyThreadSafetyMode.NONE, ::findHolders)

    fun isCarried(instruction: Int, node: Int): Boolean {
        val block = flow.block(instruction)
        if (!isRepeated(block, NO_CUT)) return false
        val seen = HashSet<Int>()
        val pending = ArrayDeque(listOf(escapes.graph.find(node)))
        while (pending.isNotEmpty()) {
            val current = pending.removeLast()
            if (!seen.add(current)) continue
            if (members[current].orEmpty().any { isAlive(it, block) }) return true
            holders[current]?.let(pending::addAll)
        }
        return false
    }

    private fun isAlive(value: Int, block: Int): Boolean {
        val op = function.op(value)
        if (op == MirOp.NULL) return false
        val definition = if (op == MirOp.PARAM) 0 else flow.block(value)
        if (op == MirOp.PHI) return definition == block || dominates(definition, block)
        if (definition == block) return op == MirOp.PARAM
        return dominates(definition, block) && isRepeated(block, definition)
    }

    private fun dominates(definition: Int, block: Int): Boolean {
        if (definition == 0) return true
        return !withoutDefinition.getOrPut(definition) { flow.reachable(listOf(0)) { it == definition } }[block]
    }

    private fun isRepeated(block: Int, cut: Int): Boolean = cycles.getOrPut(block to cut) {
        flow.reachable(flow.successors(block).filter { it != cut }) { it == cut }[block]
    }

    private fun findHolders(): Map<Int, Set<Int>> {
        val result = HashMap<Int, HashSet<Int>>()
        val seen = HashSet<Int>()
        val pending = ArrayDeque(members.keys)
        while (pending.isNotEmpty()) {
            val holder = pending.removeLast()
            if (!seen.add(holder)) continue
            for (content in escapes.graph.fields(holder).values.map(escapes.graph::find)) {
                result.getOrPut(content, ::HashSet).add(holder)
                pending.addLast(content)
            }
        }
        return result
    }

    private companion object {
        const val NO_CUT = -1
    }
}
