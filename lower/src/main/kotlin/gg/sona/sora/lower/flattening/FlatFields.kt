package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.Constructions
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class FlatFields(
    private val program: ProgramLowering,
    private val values: ValueFlow,
    private val constructions: Constructions,
    private val contents: FlatContents,
    private val nodes: FlatNodes,
    private val known: Int,
) {
    private val module = program.module
    private val open = HashSet<Int>()
    private val held = HashMap<Int, FlatContent>()

    fun find(): MutableMap<Int, FieldPlan> {
        for (info in program.classes.instantiated) if (contents.isPlain(info)) {
            program.fields.shape(info.typeInfo)?.all?.filter { it.representation.isReference && !constructions.isMissing(it.number) }?.mapTo(open) { it.number }
        }
        for (global in module.globals) if (global.isObject) exclude(global.relocations.firstOrNull { it.offset == 0 }?.target ?: continue)
        for (info in program.classes.instantiated) if (!contents.isPlain(info)) exclude(info.typeInfo)
        open.removeAll { !program.fields.isTracked(it) }
        for ((index, function) in module.functions.withIndex()) if (index < known && !function.isDeclaration && values.isReached(index)) read(index, function)
        return held.filterKeys { it in open }.mapValuesTo(LinkedHashMap()) { (field, content) ->
            FieldPlan(content, constructions.stability(field) == Constructions.CONSTRUCTED, nodes.place())
        }
    }

    private fun exclude(type: Int) {
        program.fields.shape(type)?.all?.forEach { open.remove(it.number) }
    }

    private fun read(index: Int, function: MirFunction) {
        for (instruction in 0..<function.heads.size) when (function.op(instruction)) {
            MirOp.LOAD -> if (isUnusual(function, instruction, function.type(instruction))) close(function, function.first[instruction])
            MirOp.STORE -> {
                val value = function.second[instruction]
                close(function, value)
                val field = fieldAt(function, function.first[instruction])
                if (field in open && (isUnusual(function, instruction, function.type(value)) || !hold(field, contents.of(index, value)))) open.remove(field)
            }
            MirOp.OFFSET -> if (function.third[instruction] != 0) close(function, function.first[instruction])
            else -> function.forEachOperand(instruction) { close(function, it) }
        }
    }

    private fun hold(field: Int, content: FlatContent?): Boolean = content != null && held.getOrPut(field) { content } === content

    private fun isUnusual(function: MirFunction, access: Int, type: MirType): Boolean =
        type != MirType.NARROW || function.detail(access) and MemoryFlag.VOLATILE.mask != 0

    private fun close(function: MirFunction, address: Int) {
        val field = fieldAt(function, address)
        if (field != 0) open.remove(field)
    }

    companion object {
        fun fieldAt(function: MirFunction, address: Int): Int =
            if (address >= 0 && function.op(address) == MirOp.OFFSET && function.type(address) == MirType.REF) function.third[address] else 0
    }
}
