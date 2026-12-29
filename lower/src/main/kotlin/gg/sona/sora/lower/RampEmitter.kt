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
    private val runtime: RuntimeSymbols,
    private val completion: Int,
    private val suspendedObject: Int,
    private val dispatch: Dispatch?,
) {
    private val body = analysis.body
    private val flow = analysis.flow
    private val builder = MirBuilder(target)
    private val heap = HeapEmitter(builder, runtime)
    private val cloner = FunctionCloner(flow, target)
    private val starts = analysis.suspensions.associateBy { it.start }
    private val resumed = analysis.suspensions.associateBy { it.resumeBlock }
    private val queries = LinkedHashMap<Int, Suspension>()

    fun emit(frame: CoroutineFrame?, resume: Int) {
        repeat(body.parameterTypes.size) { cloner[it] = builder.parameter(it) }
        val forwarded = analysis.forwarded.mapTo(HashSet()) { flow.successors(it).single() }
        val isKept = flow.reachable(listOf(0)) { dispatch == null && it in resumed || it in forwarded }
        for (block in 0..<flow.blockCount) if (isKept[block]) emitBlock(block, frame, resume)
        for ((branch, suspension) in queries) builder.retarget(branch, whenTrue = false, cloner.entry(suspension.resumeBlock))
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
            when (body.op(instruction)) {
                MirOp.SUSPEND -> suspend(instruction, frame)
                MirOp.RESUME -> cloner[instruction] = cloner[resumed.getValue(block).result]
                MirOp.RESUMED -> cloner[instruction] = builder.const(MirType.I1, 0)
                else -> copy(instruction)
            }
            storeLate(instruction, frame)
        }
        phis.forEach { storeLate(it, frame) }
        val suspension = analysis.suspensionEndingAt(block)
        var exit = heap.block
        when {
            suspension != null -> exit = leave(suspension, resume)
            block in analysis.forwarded -> builder.ret(cloner[body.first[flow.start(flow.successors(block).single())]])
            else -> {
                copy(flow.terminator(block))
                exit = heap.block
            }
        }
        cloner.leave(block, exit)
    }

    private fun copy(instruction: Int) {
        val suspension = suspendedBy(instruction)
        val test = suspension?.let { dispatch?.suspensionTest(body.first[instruction]) }
        if (test == null) {
            cloner.copy(instruction)
            return
        }
        val frame = cloner[suspension.start]
        val receiver = cloner[body.extra[body.second[instruction]]]
        val suspends = builder.call(test, MirType.I1, receiver)
        val nothing = builder.nullRef()
        val origin = heap.block
        val next = builder.nextBlock
        builder.branch(suspends, next, next + 1)
        heap.startBlock()
        builder.branch(next + 1)
        heap.startBlock()
        val passed = builder.phi(MirType.REF, 2)
        builder.setIncoming(passed, 0, origin, nothing)
        builder.setIncoming(passed, 1, next, frame)
        cloner[suspension.start] = passed
        cloner.copy(instruction)
        cloner[suspension.start] = frame
    }

    private fun suspendedBy(instruction: Int): Suspension? {
        val op = body.op(instruction)
        val count = body.third[instruction]
        if (op != MirOp.CALL && op != MirOp.INVOKE || count == 0) return null
        return starts[body.extra[body.second[instruction] + count - 1]]
    }

    private fun suspend(instruction: Int, frame: CoroutineFrame?) {
        val suspension = starts[instruction]
        cloner[instruction] = if (suspension == null) completion
        else checkNotNull(frame).allocate(builder, heap, suspension, completion, cloner::get)
    }

    private fun storeLate(value: Int, frame: CoroutineFrame?) {
        for (suspension in analysis.definedAfter(value)) checkNotNull(frame).store(heap, cloner[suspension.start], value, cloner[value])
    }

    private fun leave(suspension: Suspension, resume: Int): Int {
        val result = cloner[suspension.result]
        val isSuspended = builder.compare(IntPredicate.EQ, result, builder.objectAddress(suspendedObject))
        val next = builder.nextBlock
        builder.branch(isSuspended, next, next + 1)
        heap.startBlock()
        builder.ret(builder.objectAddress(suspendedObject))
        val exit = heap.startBlock()
        val frame = cloner[suspension.start]
        if (dispatch != null) {
            queries[builder.branch(builder.call(runtime.escaped, MirType.I1, frame), exit + 1, 0)] = suspension
            heap.startBlock()
        }
        builder.ret(builder.call(resume, MirType.REF, frame, result))
        return exit
    }
}
