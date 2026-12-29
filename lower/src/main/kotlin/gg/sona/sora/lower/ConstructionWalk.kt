package gg.sona.sora.lower

import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class ConstructionWalk(
    private val flow: ControlFlow,
    private val value: Int,
    private val isShared: Boolean,
    private val limit: Int,
    private val harmless: Int,
    private val summarize: (Int) -> ConstructionSummary?,
) {
    private val function = flow.function
    private val isParameter = function.op(value) == MirOp.PARAM
    private val entries = LinkedHashMap<Int, ConstructionState>()
    private val pending = ArrayDeque<Int>()
    private val escapes = ArrayList<Int>()
    private var isRecording = false
    private var visited = 0

    val tracked = IntBuffer()
    var own = FieldSet.EMPTY
        private set
    var direct = FieldSet.EMPTY
        private set
    var deep = FieldSet.EMPTY
        private set
    var early = FieldSet.EMPTY
        private set
    var repeated = FieldSet.EMPTY
        private set
    var storedOnEscape: FieldSet? = null
        private set
    private var storedOnReturn: FieldSet? = null

    val summary: ConstructionSummary get() = ConstructionSummary(own, direct + deep, early, repeated, storedOnReturn, storedOnEscape)

    fun run(): Boolean {
        val start = if (isParameter) 0 else flow.block(value)
        if (!isParameter && isCarried(start)) {
            storedOnEscape = FieldSet.EMPTY
            return false
        }
        enter(start, ConstructionState.INITIAL)
        while (pending.isNotEmpty()) {
            val block = pending.removeFirst()
            visit(block, entries.getValue(block))
            if (visited > limit) {
                storedOnEscape = FieldSet.EMPTY
                return false
            }
        }
        val closed = if (escapes.isEmpty() || entries.size == 1 && !isParameter) null else flow.reachable(escapes)
        isRecording = true
        for ((block, state) in entries) {
            if (closed != null && closed[block] && (isParameter || block != start)) escape(state) else visit(block, state)
        }
        return true
    }

    private fun isCarried(block: Int): Boolean = (flow.start(block)..<value).any { instruction ->
        var isUsed = false
        if (function.op(instruction) == MirOp.PHI) function.forEachOperand(instruction) { isUsed = isUsed || it == value }
        isUsed
    }

    private fun enter(block: Int, state: ConstructionState) {
        val known = entries[block]
        val merged = known?.merge(state) ?: state
        if (merged == known) return
        entries[block] = merged
        pending.addLast(block)
    }

    private fun visit(block: Int, entry: ConstructionState) {
        var state = entry
        val first = if (!isParameter && block == flow.block(value)) value + 1 else flow.start(block)
        val end = flow.end(block)
        for (instruction in first..<end) {
            visited++
            if (instruction == end - 1 && !isRecording) return leave(block, instruction, state)
            state = step(instruction, state) ?: return
            if (state.isEscaped) return if (isRecording) Unit else flow.successors(block).forEach(escapes::add)
        }
    }

    private fun leave(block: Int, terminator: Int, state: ConstructionState) {
        val next = step(terminator, state)
        val successors = flow.successors(block)
        if (function.op(terminator).isInvoke) {
            next?.let { pass(successors[0], it) }
            pass(successors[1], unwound(terminator, state))
        } else if (next != null) {
            successors.forEach { pass(it, next) }
        }
    }

    private fun pass(block: Int, state: ConstructionState) {
        if (!isParameter && !isShared && block == flow.block(value)) return
        if (state.isEscaped) escapes.add(block) else enter(block, state)
    }

    private fun unwound(call: Int, state: ConstructionState): ConstructionState {
        val summary = if (receives(call)) composed(call) else null
        if (summary == null) return checkNotNull(step(call, state))
        return state.copy(possible = state.possible + summary.written, isEscaped = summary.storedOnEscape != null && !isShared)
    }

    private fun step(instruction: Int, state: ConstructionState): ConstructionState? {
        val op = function.op(instruction)
        return when {
            op == MirOp.LOAD -> state.also { load(function.first[instruction], it) }
            op == MirOp.STORE -> store(instruction, state)
            op.isCall -> call(instruction, state)
            op == MirOp.RET -> if (uses(function.first[instruction])) escape(state) else state.also(::finish)
            op == MirOp.ICMP || op == MirOp.OFFSET && function.first[instruction] == value -> state
            else -> {
                var isUsed = false
                function.forEachOperand(instruction) { isUsed = isUsed || uses(it) }
                if (isUsed) escape(state) else state
            }
        }
    }

    private fun load(address: Int, state: ConstructionState) {
        val field = field(address)
        if (isRecording && field != NO_FIELD && field !in state.stored) early += field
    }

    private fun store(instruction: Int, state: ConstructionState): ConstructionState {
        if (uses(function.second[instruction])) return escape(state)
        val field = field(function.first[instruction])
        if (field == NO_FIELD) return state
        if (isRecording) {
            tracked.add(instruction)
            own += field
            if (field in state.possible) repeated += field
        }
        return state.store(field)
    }

    private fun call(instruction: Int, state: ConstructionState): ConstructionState? {
        var isUsed = false
        function.forEachOperand(instruction) { isUsed = isUsed || uses(it) }
        if (!isUsed || function.op(instruction).let { it == MirOp.CALL || it == MirOp.INVOKE } && function.first[instruction] == harmless) return state
        val summary = (if (receives(instruction)) composed(instruction) else null) ?: return escape(state)
        if (isRecording) {
            tracked.add(instruction)
            direct += summary.own
            deep += summary.nested
            early += summary.early - state.stored
            repeated += summary.repeated + (state.possible and summary.written)
            summary.storedOnEscape?.let { recordEscape(state.stored + it) }
        }
        val stored = summary.storedOnReturn ?: return null
        return ConstructionState(state.stored + stored, state.possible + summary.written, summary.storedOnEscape != null && !isShared)
    }

    private fun receives(call: Int): Boolean {
        val op = function.op(call)
        if (op != MirOp.CALL && op != MirOp.INVOKE) return false
        val first = function.second[call]
        return function.extra[first] == value && (1..<function.third[call]).none { uses(function.extra[first + it]) }
    }

    private fun composed(call: Int): ConstructionSummary? = summarize(function.first[call])

    private fun escape(state: ConstructionState): ConstructionState {
        if (isRecording) recordEscape(state.stored)
        return if (isShared) state else state.copy(isEscaped = true)
    }

    private fun recordEscape(stored: FieldSet) {
        storedOnEscape = storedOnEscape?.and(stored) ?: stored
    }

    private fun finish(state: ConstructionState) {
        if (isRecording) storedOnReturn = storedOnReturn?.and(state.stored) ?: state.stored
    }

    private fun uses(operand: Int): Boolean =
        operand == value || operand != MirFunction.NO_VALUE && function.op(operand) == MirOp.OFFSET && function.first[operand] == value

    private fun field(address: Int): Int = if (address != value && uses(address)) function.third[address] else NO_FIELD

    private companion object {
        const val NO_FIELD = 0
    }
}
