package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class TypeFlow(private val module: MirModule, private val allocators: Set<Int>, selectors: Collection<Selector>) {
    private val functions = module.functions
    private val open = addressed()
    private val states = Array(functions.size) { FunctionTypes(functions[it].parameterTypes.size, it in open) }
    private val dispatches = selectors.associateBy { it.index }
    private val targets = dispatches.mapValues { (_, selector) -> selector.targets.mapKeys { it.key.typeInfo } }
    private val pending = ArrayDeque<Int>()

    fun run() {
        functions.indices.filter { !functions[it].isDeclaration }.forEach(::enqueue)
        while (pending.isNotEmpty()) {
            val index = pending.removeFirst()
            states[index].isQueued = false
            targets[index]?.let { dispatch(index, it) } ?: analyze(index)
        }
        for ((index, function) in functions.withIndex()) if (!function.isDeclaration && index !in dispatches) resolve(index, function)
    }

    private fun addressed(): Set<Int> = buildSet {
        functions.forEachIndexed { index, function ->
            if (function.flags and OPEN != 0) add(index)
            repeat(function.heads.size) { if (function.op(it) == MirOp.FUNCTION_ADDRESS) add(function.first[it]) }
        }
    }

    private fun enqueue(index: Int) {
        val state = states[index]
        if (state.isQueued) return
        state.isQueued = true
        pending.addLast(index)
    }

    private fun analyze(index: Int): Array<TypeSet> {
        val function = functions[index]
        val values = Array(function.heads.size) { TypeSet.EMPTY }
        if (index in dispatches) return values
        do {
            var isChanged = false
            for (instruction in values.indices) {
                val merged = values[instruction] + evaluate(index, function, instruction, values)
                if (merged === values[instruction]) continue
                values[instruction] = merged
                isChanged = true
            }
        } while (isChanged)
        return values
    }

    private fun evaluate(index: Int, function: MirFunction, instruction: Int, values: Array<TypeSet>): TypeSet {
        val op = function.op(instruction)
        val isReference = function.type(instruction) == MirType.REF
        when (op) {
            MirOp.CALL, MirOp.INVOKE -> return call(index, function, instruction, values)
            MirOp.RET -> if (function.returnType == MirType.REF) finish(index, values[function.first[instruction]])
            MirOp.PHI, MirOp.SELECT -> if (isReference) return merge(function, instruction, values)
            MirOp.PARAM -> if (isReference) return states[index].parameters[function.first[instruction]]
            MirOp.GLOBAL_ADDRESS -> if (isReference) return ofObject(function.first[instruction])
            MirOp.TO_POINTER -> if (isReference && function.second[instruction] != 0) return TypeSet.of(function.second[instruction] - 1)
            MirOp.NULL -> return TypeSet.EMPTY
            else -> Unit
        }
        return if (isReference) TypeSet.UNKNOWN else TypeSet.EMPTY
    }

    private fun merge(function: MirFunction, instruction: Int, values: Array<TypeSet>): TypeSet {
        var result = TypeSet.EMPTY
        if (function.op(instruction) == MirOp.SELECT) return values[function.second[instruction]] + values[function.third[instruction]]
        function.forEachOperand(instruction) { result += values[it] }
        return result
    }

    private fun ofObject(global: Int): TypeSet {
        val type = module.globals[global].relocations.firstOrNull { it.offset == 0 } ?: return TypeSet.UNKNOWN
        return TypeSet.of(type.target)
    }

    private fun call(caller: Int, function: MirFunction, instruction: Int, values: Array<TypeSet>): TypeSet {
        val callee = function.first[instruction]
        val isReference = function.type(instruction) == MirType.REF
        val arguments = IntArray(function.third[instruction]) { function.extra[function.second[instruction] + it] }
        if (callee in allocators) {
            val type = arguments[0].takeIf { function.op(it) == MirOp.GLOBAL_ADDRESS } ?: return TypeSet.UNKNOWN
            return TypeSet.of(function.first[type])
        }
        if (functions[callee].isDeclaration) return if (isReference) TypeSet.UNKNOWN else TypeSet.EMPTY
        val targets = targets[callee] ?: return enter(caller, callee, arguments, values, 0)
        var result = TypeSet.EMPTY
        val receiver = values[arguments[0]]
        fun visit(type: Int, target: Int) {
            pass(target, 0, TypeSet.of(type))
            result += enter(caller, target, arguments, values, 1)
        }
        if (receiver.isUnknown) return enter(caller, callee, arguments, values, 0)
        receiver.forEach { type -> targets[type]?.let { visit(type, it) } }
        return result
    }

    private fun dispatch(index: Int, targets: Map<Int, Int>) {
        val state = states[index]
        if (!state.parameters[0].isUnknown) return
        for ((type, target) in targets) {
            pass(target, 0, TypeSet.of(type))
            for (parameter in 1..<state.parameters.size) if (functions[target].parameterTypes[parameter] == MirType.REF) pass(target, parameter, state.parameters[parameter])
            if (functions[target].returnType != MirType.REF) continue
            states[target].callers.add(index)
            finish(index, if (functions[target].isDeclaration) TypeSet.UNKNOWN else states[target].result)
        }
    }

    private fun enter(caller: Int, callee: Int, arguments: IntArray, values: Array<TypeSet>, first: Int): TypeSet {
        val state = states[callee]
        state.callers.add(caller)
        for (index in first until arguments.size) if (functions[callee].parameterTypes[index] == MirType.REF) pass(callee, index, values[arguments[index]])
        if (functions[callee].returnType != MirType.REF) return TypeSet.EMPTY
        return if (functions[callee].isDeclaration) TypeSet.UNKNOWN else state.result
    }

    private fun pass(callee: Int, index: Int, types: TypeSet) {
        val parameters = states[callee].parameters
        val merged = parameters[index] + types
        if (merged === parameters[index]) return
        parameters[index] = merged
        if (!functions[callee].isDeclaration) enqueue(callee)
    }

    private fun finish(index: Int, types: TypeSet) {
        val state = states[index]
        val merged = state.result + types
        if (merged === state.result) return
        state.result = merged
        state.callers.forEach(::enqueue)
    }

    private fun resolve(index: Int, function: MirFunction) {
        val values = analyze(index)
        for (instruction in values.indices) {
            val op = function.op(instruction)
            if (op != MirOp.CALL && op != MirOp.INVOKE) continue
            val targets = targets[function.first[instruction]] ?: continue
            val receiver = values[function.extra[function.second[instruction]]]
            if (receiver.isUnknown || receiver.isEmpty) continue
            val reached = HashSet<Int?>()
            receiver.forEach { reached.add(targets[it]) }
            reached.singleOrNull()?.let { function.redirect(instruction, it) }
        }
    }

    private companion object {
        val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask
    }
}
