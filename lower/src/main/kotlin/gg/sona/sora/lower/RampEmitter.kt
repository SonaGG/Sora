package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionCloner
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class RampEmitter(
    private val analysis: CoroutineAnalysis,
    target: MirFunction,
    runtime: RuntimeSymbols,
    private val completion: Int,
    private val suspendedObject: Int,
) {
    private val body = analysis.body
    private val flow = analysis.flow
    private val builder = MirBuilder(target)
    private val heap = HeapEmitter(builder, runtime)
    private val cloner = FunctionCloner(flow, target)
    private val starts = analysis.suspensions.associateBy { it.start }

    fun emit(frame: CoroutineFrame?, resume: Int) {
        repeat(body.parameterTypes.size) { cloner[it] = builder.parameter(it) }
        val resumeBlocks = analysis.suspensions.mapTo(HashSet()) { it.resumeBlock }
        val forwarded = analysis.forwarded.mapTo(HashSet()) { flow.successors(it).single() }
        val isKept = flow.reachable(listOf(0)) { it in resumeBlocks || it in forwarded }
        for (block in 0..<flow.blockCount) if (isKept[block]) emitBlock(block, frame, resume)
        cloner.finish { _, value -> cloner[value] }
    }

    private fun emitBlock(block: Int, frame: CoroutineFrame?, resume: Int) {
        cloner.enter(block, heap.startBlock())
        val phis = ArrayList<Int>()
        for (instruction in flow.start(block)..<flow.terminator(block)) {
            if (!analysis.liveness.isNeeded(instruction)) continue
            if (body.op(instruction) == MirOp.PHI) {
                cloner.copy(instruction)
                phis.add(instruction)
                continue
            }
            phis.forEach { storeLate(it, frame) }
            phis.clear()
            if (body.op(instruction) == MirOp.SUSPEND) suspend(instruction, frame) else cloner.copy(instruction)
            storeLate(instruction, frame)
        }
        phis.forEach { storeLate(it, frame) }
        val suspension = analysis.suspensionEndingAt(block)
        when {
            suspension != null -> leave(suspension, resume)
            block in analysis.forwarded -> builder.ret(cloner[body.first[flow.start(flow.successors(block).single())]])
            else -> cloner.copy(flow.terminator(block))
        }
        cloner.leave(block, heap.block)
    }

    private fun suspend(instruction: Int, frame: CoroutineFrame?) {
        val suspension = starts[instruction]
        cloner[instruction] = if (suspension == null) completion
        else checkNotNull(frame).allocate(builder, heap, suspension, completion, cloner::get)
    }

    private fun storeLate(value: Int, frame: CoroutineFrame?) {
        for (suspension in analysis.definedAfter(value)) checkNotNull(frame).store(builder, heap, cloner[suspension.start], value, cloner[value])
    }

    private fun leave(suspension: Suspension, resume: Int) {
        val result = cloner[suspension.result]
        val isSuspended = builder.compare(IntPredicate.EQ, result, builder.objectAddress(suspendedObject))
        val next = builder.nextBlock
        builder.branch(isSuspended, next, next + 1)
        heap.startBlock()
        builder.ret(builder.objectAddress(suspendedObject))
        heap.startBlock()
        builder.ret(builder.call(resume, MirType.REF, cloner[suspension.start], result))
    }
}
