package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp

internal class UnitSplitter(private val module: MirModule) {
    private val names = LinkNames(module)
    private val isForeign = BooleanArray(module.functions.size) { module.functions[it].flags and FunctionFlag.FOREIGN.mask != 0 }

    fun split(): UnitPlan {
        val functionKeys = Array(module.functions.size, ::unitOfFunction)
        val globalKeys = Array(module.globals.size) { "$DATA${StableHash.bucket(names.globals[it], BUCKETS)}" }
        val keys = (functionKeys.asSequence().filterNotNull() + globalKeys).toSortedSet().toList()
        val positions = keys.withIndex().associate { (index, key) -> key to index }
        val functionUnits = IntArray(functionKeys.size) { index -> functionKeys[index]?.let(positions::getValue) ?: EXTERNAL }
        val globalUnits = IntArray(globalKeys.size) { positions.getValue(globalKeys[it]) }
        val functions = members(functionUnits, keys.size)
        val globals = members(globalUnits, keys.size)
        val units = keys.indices.map { index -> unit(keys[index], functions[index], globals[index]) }
        return UnitPlan(
            module,
            units,
            Array(names.functions.size) { names.functions[it].encodeToByteArray() },
            Array(names.globals.size) { names.globals[it].encodeToByteArray() },
            functionUnits,
            globalUnits,
        )
    }

    private fun unit(key: String, functions: IntBuffer, globals: IntBuffer): CodegenUnit {
        val sortedFunctions = sorted(functions, names.functions)
        val sortedGlobals = sorted(globals, names.globals)
        val weight = sortedFunctions.sumOf { module.functions[it].heads.size.toLong() } * INSTRUCTION_WEIGHT +
            sortedGlobals.sumOf { module.globals[it].relocations.size + 1L }
        return CodegenUnit(key, sortedFunctions, sortedGlobals, weight, key == FOREIGN)
    }

    private fun sorted(members: IntBuffer, names: Array<String>): IntArray =
        members.array().asSequence().take(members.size).sortedBy(names::get).toList().toIntArray()

    private fun members(units: IntArray, count: Int): List<IntBuffer> {
        val result = List(count) { IntBuffer() }
        units.forEachIndexed { index, unit -> if (unit != EXTERNAL) result[unit].add(index) }
        return result
    }

    private fun unitOfFunction(index: Int): String? {
        val function = module.functions[index]
        return when {
            function.isDeclaration -> null
            callsForeign(function) -> FOREIGN
            else -> function.origin ?: "$SHARED${StableHash.bucket(names.functions[index], BUCKETS)}"
        }
    }

    private fun callsForeign(function: MirFunction): Boolean = (0..<function.heads.size).any { index ->
        when (function.op(index)) {
            MirOp.CALL, MirOp.INVOKE, MirOp.FUNCTION_ADDRESS -> isForeign[function.first[index]]
            else -> false
        }
    }

    private companion object {
        const val EXTERNAL = -1
        const val BUCKETS = 8
        const val INSTRUCTION_WEIGHT = 4
        const val DATA = "~data:"
        const val FOREIGN = "~foreign"
        const val SHARED = "~shared:"
    }
}
