package gg.sona.sora.lower

import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.Liveness
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class SuspendingPath(val body: MirFunction, private val completion: Int) {
    val flow = ControlFlow(body)
    val liveness = Liveness(flow)
    private val suspending = BooleanArray(flow.blockCount, ::usesCompletion)
    private val returning = reaching({ body.op(flow.terminator(it)) == MirOp.RET && !suspending[it] }) { !suspending[it] }
    val start = findStart()
    val direct: BooleanArray by lazy { flow.reachable(listOf(0)) { it == start } }
    val separated: BooleanArray by lazy { flow.reachable(listOf(start)) }
    val joins: List<Int> by lazy { instructions(start).filter { body.op(it) == MirOp.PHI && liveness.isNeeded(it) } }
    private val captured by lazy { liveness.atEntry(start).filter { it != completion } }
    val recreated: List<Int> by lazy { captured.filter { body.op(it) in RECREATED } }
    val arguments: List<Int> by lazy { captured.filter { body.op(it) !in RECREATED } + joins }

    val isWorthSeparating: Boolean
        get() = start != ControlFlow.NO_BLOCK && !isRepeated() && !isUnwindTarget() && size(direct) <= LARGEST_DIRECT &&
            size(separated) >= SMALLEST_SEPARATED && arguments.size <= MOST_ARGUMENTS && arguments.all(::isPassable)

    fun instructions(block: Int): IntRange = flow.start(block)..<flow.end(block)

    private fun usesCompletion(block: Int): Boolean = instructions(block).any { instruction ->
        var isUsed = body.op(instruction) == MirOp.SUSPEND
        body.forEachOperand(instruction) { isUsed = isUsed || it == completion }
        isUsed
    }

    private fun findStart(): Int {
        if (!returning[0]) return ControlFlow.NO_BLOCK
        val needing = reaching({ suspending[it] }) { true }
        val first = flow.reachable(listOf(0)) { !returning[it] }
        val starts = (0..<flow.blockCount).filter { block -> !returning[block] && needing[block] && flow.predecessors(block).any { first[it] } }
        return starts.singleOrNull() ?: ControlFlow.NO_BLOCK
    }

    private fun reaching(isTarget: (Int) -> Boolean, isIncluded: (Int) -> Boolean): BooleanArray {
        val result = BooleanArray(flow.blockCount, isTarget)
        val pending = ArrayDeque(result.indices.filter { result[it] })
        while (pending.isNotEmpty()) {
            for (previous in flow.predecessors(pending.removeLast())) {
                if (result[previous] || !isIncluded(previous)) continue
                result[previous] = true
                pending.add(previous)
            }
        }
        return result
    }

    private fun isRepeated(): Boolean = flow.predecessors(start).any { separated[it] }

    private fun isUnwindTarget(): Boolean = flow.predecessors(start).any { previous ->
        val terminator = flow.terminator(previous)
        body.op(terminator).isInvoke && body.extra[body.second[terminator] + body.third[terminator] + 1] == start
    }

    private fun size(blocks: BooleanArray): Int = blocks.indices.sumOf { if (blocks[it]) instructions(it).count(liveness::isNeeded) else 0 }

    private fun isPassable(value: Int): Boolean {
        val isInterior = body.type(value) == MirType.REF && (body.op(value) == MirOp.OFFSET || body.op(value) == MirOp.INDEX)
        val block = flow.block(value)
        val isRedefined = block != ControlFlow.NO_BLOCK && block != start && separated[block]
        return body.type(value) in PASSABLE && !isInterior && !isRedefined
    }

    private companion object {
        const val LARGEST_DIRECT = 80
        const val SMALLEST_SEPARATED = 24
        const val MOST_ARGUMENTS = 10
        val RECREATED = setOf(MirOp.CONST, MirOp.NULL, MirOp.GLOBAL_ADDRESS, MirOp.FUNCTION_ADDRESS, MirOp.THREAD)
        val PASSABLE = setOf(MirType.I1, MirType.I8, MirType.I16, MirType.I32, MirType.I64, MirType.F32, MirType.F64, MirType.REF, MirType.PTR)
    }
}
