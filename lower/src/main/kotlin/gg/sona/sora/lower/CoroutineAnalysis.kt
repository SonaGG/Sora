package gg.sona.sora.lower

import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.Liveness
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import java.util.BitSet

internal class CoroutineAnalysis(val body: MirFunction, private val completion: Int, unitObject: Int) {
    val flow = ControlFlow(body)
    val liveness = Liveness(flow)
    val suspensions = ArrayList<Suspension>()
    val forwarded = HashSet<Int>()
    val slots = ArrayList<SpillSlot>()
    val recreated = LinkedHashSet<Int>()
    private val tails = TailSuspensions(flow, unitObject)
    private val assigned = LinkedHashMap<Int, SpillSlot>()
    private val spilled = ArrayList<List<Int>>()
    private val late = HashMap<Int, ArrayList<Suspension>>()
    private val reachable = HashMap<Suspension, BooleanArray>()

    val values: Set<Int> get() = assigned.keys

    init {
        for (block in 0..<flow.blockCount) {
            val resume = flow.start(block)
            if (body.op(resume) == MirOp.RESUME) add(resume, block)
        }
        suspensions.forEach(::spill)
        assignSlots()
    }

    fun slot(value: Int): SpillSlot = assigned.getValue(value)

    fun spilledAt(suspension: Suspension): List<Int> = spilled[suspension.label]

    fun isDefinedBefore(value: Int, suspension: Suspension): Boolean = when (flow.block(value)) {
        ControlFlow.NO_BLOCK -> true
        suspension.startBlock -> value < suspension.start
        else -> liveness.isLiveAtEntry(value, suspension.startBlock)
    }

    fun definedAfter(value: Int): List<Suspension> = late[value].orEmpty()

    fun suspensionEndingAt(block: Int): Suspension? = suspensions.firstOrNull { it.exitBlock == block }

    fun staleSlots(suspension: Suspension): List<SpillSlot> = slots.filter { slot ->
        slot.representation.isReference && !slot.suspensions[suspension.label] && suspensions.any { other ->
            slot.suspensions[other.label] && reachableFrom(other)[suspension.startBlock]
        }
    }

    private fun reachableFrom(suspension: Suspension): BooleanArray = reachable.getOrPut(suspension) { flow.reachable(listOf(suspension.resumeBlock)) }

    private fun add(resume: Int, block: Int) {
        val exit = flow.predecessors(block).single()
        if (tails.isTail(block)) {
            forwarded.add(exit)
            return
        }
        val start = body.second[resume]
        suspensions.add(Suspension(suspensions.size, start, flow.block(start), body.first[resume], exit, block))
    }

    private fun spill(suspension: Suspension) {
        val live = ArrayList<Int>()
        for (value in liveness.atEntry(suspension.resumeBlock)) {
            if (isRecreated(value)) {
                recreated.add(value)
                continue
            }
            check(body.op(value) !in ADDRESSES || body.type(value) != MirType.REF) { "Interior address is live across a suspension in ${body.name}" }
            live.add(value)
            if (!isDefinedBefore(value, suspension)) late.getOrPut(value, ::ArrayList).add(suspension)
        }
        spilled.add(live)
    }

    private fun assignSlots() {
        val lifetimes = LinkedHashMap<Int, BitSet>()
        spilled.forEachIndexed { label, live -> for (value in live) lifetimes.getOrPut(value, ::BitSet).set(label) }
        for ((value, lifetime) in lifetimes) {
            val representation = representation(value)
            val slot = slots.firstOrNull { it.representation == representation && !it.suspensions.intersects(lifetime) }
                ?: SpillSlot(representation).also(slots::add)
            slot.suspensions.or(lifetime)
            assigned[value] = slot
        }
    }

    private fun isRecreated(value: Int): Boolean = value == completion || body.op(value) in RECREATED

    private fun representation(value: Int): Representation = when (val type = body.type(value)) {
        MirType.I1 -> Representation.BOOLEAN
        MirType.I8 -> Representation.BYTE
        MirType.I16 -> Representation.SHORT
        MirType.I32 -> Representation.INT
        MirType.I64 -> Representation.LONG
        MirType.F32 -> Representation.FLOAT
        MirType.F64 -> Representation.DOUBLE
        MirType.REF -> Representation.REFERENCE
        MirType.PTR -> Representation.POINTER
        MirType.V128 -> Representation(ValueKind.VECTOR)
        MirType.VOID, MirType.I64_I64, MirType.I64_F64, MirType.F64_I64, MirType.F64_F64, MirType.NARROW ->
            error("$type is not kept across suspensions")
    }

    private companion object {
        val RECREATED = setOf(MirOp.CONST, MirOp.NULL, MirOp.GLOBAL_ADDRESS, MirOp.FUNCTION_ADDRESS, MirOp.THREAD, MirOp.SUSPEND)
        val ADDRESSES = setOf(MirOp.OFFSET, MirOp.INDEX)
    }
}
