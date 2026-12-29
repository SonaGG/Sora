package gg.sona.sora.mir

class ParameterScan(
    private val index: Int,
    private val flow: ControlFlow,
    private val table: ParameterTable,
    private val facts: ParameterFacts,
    private val harmless: HarmlessCalls,
) {
    private val function = flow.function
    private val reached = ReachedBlocks(flow)

    fun run() {
        for (block in 0..<flow.blockCount) {
            if (block in reached) for (instruction in flow.start(block)..<flow.end(block)) visit(instruction)
        }
        prove()
    }

    private fun visit(instruction: Int) {
        when (function.op(instruction)) {
            MirOp.PARAM -> Unit
            MirOp.OFFSET -> if (function.op(function.first[instruction]) != MirOp.PARAM) keep(function.first[instruction])
            MirOp.LOAD -> read(instruction)
            MirOp.CALL, MirOp.INVOKE -> pass(instruction)
            else -> function.forEachOperand(instruction, ::keep)
        }
    }

    private fun read(load: Int) {
        val address = function.first[load]
        val parameter = holder(address) ?: return keep(address)
        val number = function.third[address]
        val flags = function.detail(load)
        if (number == 0 || function.type(load) == MirType.NARROW || flags and MemoryFlag.VOLATILE.mask != 0 || !facts.isConstant(number)) return parameter.keep()
        parameter.add(ParameterField(function.second[address], number, function.type(load), function.second[load], flags, function.third[load]))
    }

    private fun pass(call: Int) {
        val callee = function.first[call]
        repeat(function.third[call]) { position ->
            val argument = function.extra[function.second[call] + position]
            val receiver = table[callee, position]
            if (receiver != null) table.sites.add(ArgumentSite(index, argument, receiver))
            if (receiver != null && function.op(argument) == MirOp.PARAM) table[index, argument]?.receivers?.add(receiver)
            else keep(argument)
        }
    }

    private fun holder(address: Int): Parameter? {
        if (function.op(address) != MirOp.OFFSET) return null
        val base = function.first[address]
        return if (function.op(base) == MirOp.PARAM) table[index, base] else null
    }

    private fun keep(value: Int) {
        if (value == MirFunction.NO_VALUE) return
        if (function.op(value) == MirOp.PARAM) table[index, value]?.keep() else holder(value)?.keep()
    }

    private fun prove() {
        var block = 0
        val visited = HashSet<Int>()
        while (visited.add(block)) {
            for (instruction in flow.start(block)..<flow.terminator(block)) if (!proves(instruction)) return
            val terminator = flow.terminator(block)
            if (function.op(terminator) != MirOp.BR) {
                proves(terminator)
                return
            }
            block = function.first[terminator]
        }
    }

    private fun proves(instruction: Int): Boolean {
        val op = function.op(instruction)
        if (op == MirOp.LOAD) {
            val address = function.first[instruction]
            holder(address)?.proven?.add(function.third[address])
        }
        if (op == MirOp.CALL || op == MirOp.INVOKE) {
            repeat(function.third[instruction]) { position ->
                val argument = function.extra[function.second[instruction] + position]
                val receiver = table[function.first[instruction], position]
                if (receiver != null && function.op(argument) == MirOp.PARAM) table[index, argument]?.firstReceivers?.add(receiver)
            }
        }
        return !op.hasEffect || op == MirOp.CALL && function.first[instruction] in harmless
    }
}
