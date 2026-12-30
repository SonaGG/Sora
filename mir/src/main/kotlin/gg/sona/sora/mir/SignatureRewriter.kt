package gg.sona.sora.mir

class SignatureRewriter(private val index: Int, private val source: MirFunction, private val module: MirModule, private val table: ParameterTable) {
    private val target = MirFunction(source.name, source.returnType, source.parameterTypes.indices.flatMap(::typesOf), source.flags, source.copies, source.results)
    private val builder = MirBuilder(target)
    private val flow = ControlFlow(source)
    private val cloner = FunctionCloner(flow, target)
    private val firstArguments = source.parameterTypes.indices.runningFold(0) { total, position -> total + typesOf(position).size }

    fun rewrite(): MirFunction {
        target.origin = source.origin
        target.identity = source.identity
        for (block in 0..<flow.blockCount) {
            cloner.enter(block, builder.startBlock())
            if (block == 0) receiveParameters()
            for (instruction in flow.start(block)..<flow.end(block)) copy(instruction)
            cloner.leave(block, builder.nextBlock - 1)
        }
        cloner.finish { _, value -> cloner[value] }
        target.trim()
        return target
    }

    private fun promoted(function: Int, position: Int): Parameter? = table[function, position]?.takeIf { it.isPromoted }

    private fun typesOf(position: Int): List<MirType> =
        promoted(index, position)?.fields?.map { it.type } ?: listOf(source.parameterTypes[position])

    private fun receiveParameters() {
        for (position in source.parameterTypes.indices) {
            cloner[position] = if (promoted(index, position) == null) builder.parameter(firstArguments[position]) else builder.nullRef()
        }
    }

    private fun copy(instruction: Int) {
        when (source.op(instruction)) {
            MirOp.LOAD -> cloner[instruction] = received(instruction) ?: cloner.copy(instruction)
            MirOp.CALL, MirOp.INVOKE -> call(instruction)
            else -> cloner.copy(instruction)
        }
    }

    private fun received(load: Int): Int? {
        val address = source.first[load]
        if (source.op(address) != MirOp.OFFSET) return null
        return received(source.first[address], source.third[address])
    }

    private fun received(holder: Int, field: Int): Int? {
        if (source.op(holder) != MirOp.PARAM) return null
        val position = promoted(index, holder)?.positionOf(field) ?: return null
        return if (position < 0) null else builder.parameter(firstArguments[holder] + position)
    }

    private fun call(instruction: Int) {
        val callee = source.first[instruction]
        if (!table.isChanged(callee)) {
            cloner.copy(instruction)
            return
        }
        if (source.sources != null) target.location = source.locations[instruction]
        val arguments = List(source.third[instruction]) { position ->
            val argument = source.extra[source.second[instruction] + position]
            promoted(callee, position)?.fields?.map { received(argument, it.number) ?: load(cloner[argument], it) } ?: listOf(cloner[argument])
        }
        cloner.call(instruction, arguments.flatten().toIntArray())
    }

    private fun load(holder: Int, field: ParameterField): Int {
        val value = builder.load(field.type, builder.offset(holder, field.offset, field.number), field.alignment, field.flags)
        target.keepStable(value, field.stability)
        return value
    }
}
