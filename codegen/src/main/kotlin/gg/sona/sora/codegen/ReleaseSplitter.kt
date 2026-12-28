package gg.sona.sora.codegen

import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.RelocationKind

internal class ReleaseSplitter(private val module: MirModule, largestUnit: Int) {
    private val names = LinkNames(module)
    private val calls = CallGraph(module)
    private val partition = ProgramPartition(module, names, calls, largestUnit)
    private val functionUnits = partition.functionUnits
    private val globalUnits = partition.globalUnits
    private val sharedFunctions = BooleanArray(module.functions.size)
    private val sharedGlobals = BooleanArray(module.globals.size)
    private val isCopied = BooleanArray(module.functions.size)

    fun split(): UnitPlan {
        val functions = members(functionUnits, names.functions)
        val globals = members(globalUnits, names.globals)
        val units = partition.keys.indices.map { unit(it, functions[it], globals[it]) }
        units.forEachIndexed(::share)
        return UnitPlan(
            module,
            units,
            Array(names.functions.size) { names.functions[it].encodeToByteArray() },
            Array(names.globals.size) { names.globals[it].encodeToByteArray() },
            functionUnits,
            globalUnits,
            sharedFunctions,
            sharedGlobals,
        )
    }

    private fun unit(index: Int, functions: IntArray, globals: IntArray): CodegenUnit {
        val key = partition.keys[index]
        val imports = UnitImports(module, partition, calls)
        imports.collect(index, functions)
        val weight = functions.sumOf { module.functions[it].heads.size.toLong() }
        return CodegenUnit(
            key,
            functions,
            globals,
            weight,
            key == ProgramPartition.FOREIGN,
            sorted(imports.copies, names.functions),
            sorted(imports.bodies, names.functions),
            sorted(imports.data, names.globals),
        )
    }

    private fun share(index: Int, unit: CodegenUnit) {
        unit.copies.forEach { isCopied[it] = true }
        for (members in listOf(unit.functions, unit.copies, unit.bodies)) members.forEach { share(module.functions[it], index) }
        for (members in listOf(unit.globals, unit.data)) members.forEach { share(module.globals[it], index) }
        unit.bodies.forEach { sharedFunctions[it] = true }
        unit.data.forEach { sharedGlobals[it] = true }
        unit.copies.forEach { isCopied[it] = false }
    }

    private fun share(function: MirFunction, unit: Int) {
        for (instruction in 0..<function.heads.size) {
            val target = function.first[instruction]
            when (function.op(instruction)) {
                MirOp.CALL, MirOp.INVOKE, MirOp.FUNCTION_ADDRESS -> if (functionUnits[target] != unit && !isCopied[target]) sharedFunctions[target] = true
                MirOp.GLOBAL_ADDRESS -> if (globalUnits[target] != unit) sharedGlobals[target] = true
                else -> Unit
            }
        }
    }

    private fun share(global: MirGlobal, unit: Int) {
        for (relocation in global.relocations) {
            val target = relocation.target
            if (relocation.kind == RelocationKind.FUNCTION_32) {
                if (functionUnits[target] != unit) sharedFunctions[target] = true
            } else if (globalUnits[target] != unit) {
                sharedGlobals[target] = true
            }
        }
    }

    private fun members(units: IntArray, names: Array<String>): List<IntArray> {
        val result = List(partition.keys.size) { IntBuffer() }
        units.forEachIndexed { index, unit -> if (unit != ProgramPartition.NONE) result[unit].add(index) }
        return result.map { sorted(it, names) }
    }

    private fun sorted(members: IntBuffer, names: Array<String>): IntArray =
        members.array().asSequence().take(members.size).sortedBy(names::get).toList().toIntArray()
}
