package gg.sona.sora.mir

class FunctionCloner(private val flow: ControlFlow, private val target: MirFunction) {
    private val source = flow.function
    private val values = IntArray(source.heads.size) { MirFunction.NO_VALUE }
    private val entries = IntArray(flow.blockCount) { ControlFlow.NO_BLOCK }
    private val exits = IntArray(flow.blockCount) { ControlFlow.NO_BLOCK }
    private val terminators = IntBuffer()
    private val phis = IntBuffer()

    init {
        source.sources?.let(target::trace)
    }

    operator fun get(value: Int): Int = values[value]

    operator fun set(value: Int, copy: Int) {
        values[value] = copy
    }

    fun entry(block: Int): Int = entries[block]

    fun exit(block: Int): Int = exits[block]

    fun enter(block: Int, copy: Int) {
        entries[block] = copy
    }

    fun leave(block: Int, copy: Int) {
        exits[block] = copy
    }

    fun copy(instruction: Int): Int {
        val op = source.op(instruction)
        if (source.sources != null) target.location = source.locations[instruction]
        val copy = when {
            op == MirOp.PHI -> phi(instruction)
            op == MirOp.RET -> append(instruction, optional(source.first[instruction]), 0, 0)
            op == MirOp.SWITCH -> switch(instruction)
            op == MirOp.RESUME -> append(instruction, values[source.first[instruction]], values[source.second[instruction]], 0)
            op.takesList -> call(instruction, op)
            else -> append(instruction, field(instruction, op, 0), field(instruction, op, 1), field(instruction, op, 2))
        }
        if (op.isTerminator) terminators.add(copy)
        values[instruction] = copy
        return copy
    }

    fun finish(valueAt: (block: Int, value: Int) -> Int) {
        for (index in 0..<terminators.size) retarget(terminators[index])
        for (index in 0..<phis.size step 2) connect(phis[index], phis[index + 1], valueAt)
    }

    private fun append(instruction: Int, first: Int, second: Int, third: Int): Int =
        target.append(source.op(instruction), source.type(instruction), source.heads[instruction] ushr 16, first, second, third)

    private fun field(instruction: Int, op: MirOp, index: Int): Int {
        val value = source.operand(instruction, index)
        return if (index < op.operandCount) values[value] else value
    }

    private fun optional(value: Int): Int = if (value == MirFunction.NO_VALUE) value else values[value]

    private fun phi(instruction: Int): Int {
        val count = source.second[instruction]
        val start = target.extra.size
        repeat(count * 2) { target.extra.add(0) }
        return append(instruction, start, count, 0).also {
            phis.add(instruction)
            phis.add(it)
        }
    }

    private fun switch(instruction: Int): Int {
        val start = target.extra.size
        repeat(1 + source.third[instruction] * 2) { target.extra.add(source.extra[source.second[instruction] + it]) }
        return append(instruction, values[source.first[instruction]], start, source.third[instruction])
    }

    fun call(instruction: Int, arguments: IntArray, type: MirType = source.type(instruction)): Int {
        if (source.sources != null) target.location = source.locations[instruction]
        val copy = call(instruction, source.op(instruction), arguments, type)
        if (source.op(instruction).isTerminator) terminators.add(copy)
        values[instruction] = copy
        return copy
    }

    private fun call(instruction: Int, op: MirOp): Int =
        call(instruction, op, IntArray(source.third[instruction]) { values[source.extra[source.second[instruction] + it]] }, source.type(instruction))

    private fun call(instruction: Int, op: MirOp, arguments: IntArray, type: MirType): Int {
        val start = target.extra.size
        val count = source.third[instruction]
        arguments.forEach(target.extra::add)
        if (op.isInvoke) repeat(2) { target.extra.add(source.extra[source.second[instruction] + count + it]) }
        return target.append(op, type, source.detail(instruction), field(instruction, op, 0), start, arguments.size)
    }

    private fun retarget(terminator: Int) {
        val second = target.second[terminator]
        val third = target.third[terminator]
        when (target.op(terminator)) {
            MirOp.BR -> target.first[terminator] = entries[target.first[terminator]]
            MirOp.COND_BR -> {
                target.second[terminator] = entries[second]
                target.third[terminator] = entries[third]
            }
            MirOp.SWITCH -> {
                target.extra[second] = entries[target.extra[second]]
                repeat(third) { target.extra[second + 2 + it * 2] = entries[target.extra[second + 2 + it * 2]] }
            }
            MirOp.INVOKE, MirOp.INVOKE_INDIRECT -> repeat(2) { target.extra[second + third + it] = entries[target.extra[second + third + it]] }
            else -> Unit
        }
    }

    private fun connect(instruction: Int, copy: Int, valueAt: (Int, Int) -> Int) {
        val from = source.first[instruction]
        val to = target.first[copy]
        var count = 0
        repeat(source.second[instruction]) {
            val block = source.extra[from + it * 2]
            if (exits[block] == ControlFlow.NO_BLOCK) return@repeat
            target.extra[to + count * 2] = exits[block]
            target.extra[to + count * 2 + 1] = valueAt(block, source.extra[from + it * 2 + 1])
            count++
        }
        target.second[copy] = count
    }
}
