package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class StaticInitialization(private val program: ProgramLowering, private val initializers: List<LazyInitializer>) {
    private val module = program.module
    private val owners = initializers.flatMap { initializer -> program.initialized[initializer.function].orEmpty().map { it to initializer.function } }.toMap()
    private val flags = initializers.associate { it.flag to it.function }
    private val targets = program.dispatch.all.associate { selector -> selector.index to selector.targets.mapKeys { it.key.typeInfo } }
    private val done = HashSet<Int>()

    fun run() {
        for (initializer in initializers) if (initializer.function !in done) attempt(initializer.function)
        if (done.isEmpty()) return
        val finished = flags.filterValues { it in done }.keys
        for (function in done) finish(function)
        for (function in module.functions) complete(function, finished)
    }

    private fun attempt(function: Int) {
        val memory = EvaluatedMemory(program, owners, done::contains)
        val calls = EvaluatedCalls(program, memory, flags, done::contains)
        try {
            StaticEvaluator(program, memory, calls, targets).run(function, emptyList())
        } catch (_: EvaluationFailure) {
            return
        }
        StaticObjectWriter(program, memory, module.functions[function].name).write()
        done.addAll(calls.finished)
    }

    private fun finish(index: Int) {
        val function = module.functions[index]
        val result = MirFunction(function.name, function.returnType, function.parameterTypes, function.flags)
        val builder = MirBuilder(result)
        builder.startBlock()
        builder.ret()
        result.origin = function.origin
        result.identity = function.identity
        result.trim()
        module.replace(index, result)
        program.initialized.remove(index)
    }

    private fun complete(function: MirFunction, finished: Set<Int>) {
        for (instruction in 0..<function.heads.size) {
            if (function.op(instruction) != MirOp.LOAD) continue
            val address = function.first[instruction]
            if (function.op(address) == MirOp.GLOBAL_ADDRESS && function.first[address] in finished) function.replaceWithConstant(instruction, 1)
        }
    }
}
