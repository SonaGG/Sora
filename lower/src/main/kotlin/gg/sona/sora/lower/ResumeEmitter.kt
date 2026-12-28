package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionCloner
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ResumeEmitter(
    private val analysis: CoroutineAnalysis,
    target: MirFunction,
    runtime: RuntimeSymbols,
    private val completion: Int,
    private val suspendedObject: Int,
    private val frame: CoroutineFrame,
) {
    private val body = analysis.body
    private val flow = analysis.flow
    private val suspensions = analysis.suspensions
    private val builder = MirBuilder(target)
    private val heap = HeapEmitter(builder, runtime)
    private val cloner = FunctionCloner(flow, target)
    private val starts = suspensions.associateBy { it.start }
    private val resumed = suspensions.associateBy { it.resumeBlock }
    private val values = analysis.values.toList()
    private val numbers = values.withIndex().associate { it.value to it.index }
    private val exits = arrayOfNulls<IntArray>(flow.blockCount + suspensions.size)
    private val entries = IntArray(suspensions.size)
    private val checks = LinkedHashMap<Int, Suspension>()
    private val returns = IntArray(suspensions.size)
    private val merges = ArrayList<ValueMerge>()
    private val self = builder.parameter(0)
    private val result = builder.parameter(1)
    private var no = MirFunction.NO_VALUE
    private var yes = MirFunction.NO_VALUE
    private lateinit var isKept: BooleanArray

    fun emit() {
        val forwarded = analysis.forwarded.mapTo(HashSet()) { flow.successors(it).single() }
        isKept = flow.reachable(suspensions.map { it.resumeBlock }) { it in forwarded }
        enter()
        for (block in 0..<flow.blockCount) if (isKept[block]) emitBlock(block)
        leaveSuspended()
        suspensions.forEach { builder.retarget(returns[it.label], cloner.entry(it.resumeBlock)) }
        merges.forEach(::connect)
        cloner.finish(::valueAt)
    }

    private fun enter() {
        heap.startBlock()
        no = builder.const(MirType.I1, 0)
        yes = builder.const(MirType.I1, 1)
        for (value in analysis.recreated) recreate(value)
        if (frame.hasLabel) {
            val first = builder.nextBlock
            val labels = IntArray(suspensions.size - 1) { it }
            builder.switch(frame.loadLabel(builder, heap, self), first + labels.size, labels, IntArray(labels.size) { first + it })
        }
        for (suspension in suspensions) {
            if (frame.hasLabel) heap.startBlock()
            entries[suspension.label] = heap.block
            val spilled = analysis.spilledAt(suspension)
            val loaded = IntArray(values.size) { MirFunction.NO_VALUE }
            for (value in spilled) loaded[numbers.getValue(value)] = frame.load(builder, heap, self, value)
            exits[flow.blockCount + suspension.label] = loaded
            returns[suspension.label] = builder.branch(0)
        }
    }

    private fun recreate(value: Int) {
        when {
            value == completion -> cloner[value] = frame.loadCompletion(builder, heap, self)
            body.op(value) == MirOp.SUSPEND -> cloner[value] = self
            else -> cloner.copy(value)
        }
    }

    private fun emitBlock(block: Int) {
        cloner.enter(block, heap.startBlock())
        merge(block)
        val phis = ArrayList<Int>()
        for (instruction in flow.start(block)..<flow.terminator(block)) {
            if (!analysis.liveness.isNeeded(instruction) || instruction in analysis.recreated) continue
            when (body.op(instruction)) {
                MirOp.PHI -> {
                    cloner.copy(instruction)
                    phis.add(instruction)
                    continue
                }
                MirOp.RESUME -> cloner[instruction] = choose(checkNotNull(resumed[block]), MirType.REF) { suspension -> cloner[suspension.result] to result }
                MirOp.RESUMED -> cloner[instruction] = choose(checkNotNull(resumed[block]), MirType.I1) { no to yes }
                else -> {
                    storeLate(phis)
                    if (body.op(instruction) == MirOp.SUSPEND) suspend(instruction) else cloner.copy(instruction)
                    storeLate(instruction)
                }
            }
        }
        storeLate(phis)
        leave(block)
    }

    private fun leave(block: Int) {
        val suspension = analysis.suspensionEndingAt(block)
        when {
            suspension != null -> {
                val isSuspended = builder.compare(IntPredicate.EQ, cloner[suspension.result], builder.objectAddress(suspendedObject))
                checks[builder.branch(isSuspended, 0, 0)] = suspension
            }
            block in analysis.forwarded -> builder.ret(cloner[body.first[flow.start(flow.successors(block).single())]])
            else -> cloner.copy(flow.terminator(block))
        }
        cloner.leave(block, heap.block)
        exits[block] = IntArray(values.size) { cloner[values[it]] }
    }

    private fun suspend(instruction: Int) {
        val suspension = starts[instruction]
        if (suspension == null) {
            cloner[instruction] = frame.loadCompletion(builder, heap, self)
            return
        }
        cloner[instruction] = self
        frame.save(builder, heap, self, suspension, cloner::get)
    }

    private fun storeLate(phis: ArrayList<Int>) {
        phis.forEach(::storeLate)
        phis.clear()
    }

    private fun storeLate(value: Int) {
        if (analysis.definedAfter(value).isNotEmpty()) frame.store(builder, heap, self, value, cloner[value])
    }

    private fun choose(suspension: Suspension, type: MirType, sources: (Suspension) -> Pair<Int, Int>): Int {
        if (!isKept[suspension.exitBlock]) return if (type == MirType.I1) yes else result
        val (direct, later) = sources(suspension)
        val phi = builder.phi(type, 2)
        builder.setIncoming(phi, 0, cloner.exit(suspension.exitBlock), direct)
        builder.setIncoming(phi, 1, entries[suspension.label], later)
        return phi
    }

    private fun merge(block: Int) {
        val sources = flow.predecessors(block).filter { isKept[it] } + listOfNotNull(resumed[block]?.let { flow.blockCount + it.label })
        for (value in values) {
            if (!analysis.liveness.isLiveAtEntry(value, block)) continue
            val number = numbers.getValue(value)
            val known = sources.mapTo(HashSet()) { exits[it]?.get(number) }
            val single = known.singleOrNull()
            if (single != null) {
                cloner[value] = single
                continue
            }
            val phi = builder.phi(body.type(value), sources.size)
            merges.add(ValueMerge(phi, number, sources))
            cloner[value] = phi
        }
    }

    private fun connect(merge: ValueMerge) = merge.sources.forEachIndexed { index, source ->
        val block = if (source < flow.blockCount) cloner.exit(source) else entries[source - flow.blockCount]
        builder.setIncoming(merge.phi, index, block, checkNotNull(exits[source])[merge.number])
    }

    private fun leaveSuspended() {
        if (checks.isEmpty()) return
        val block = heap.startBlock()
        builder.ret(builder.objectAddress(suspendedObject))
        for ((branch, suspension) in checks) {
            builder.retarget(branch, whenTrue = true, block)
            builder.retarget(branch, whenTrue = false, cloner.entry(suspension.resumeBlock))
        }
    }

    private fun valueAt(block: Int, value: Int): Int = numbers[value]?.let { checkNotNull(exits[block])[it] } ?: cloner[value]
}
