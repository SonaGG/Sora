package gg.sona.sora.lower.survey

import gg.sona.sora.lower.FieldTable
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.TypeSet
import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class TypeReach(private val program: ProgramLowering, private val values: ValueFlow, val leaked: Set<Int>) {
    private val module = program.module
    private val contents = HashMap<Int, HashSet<Int>>()
    private val mixed = HashSet<Int>()
    private val roots = HashSet<Int>()
    private val known = HashMap<Int, Set<Int>>()
    private val array = program.arrays.typeInfo

    private val shared: Set<Int> by lazy(LazyThreadSafetyMode.NONE) { closure(roots + UNKNOWN) }

    fun run() {
        for ((index, function) in module.functions.withIndex()) if (!function.isDeclaration && values.isReached(index)) read(index, function)
        for (global in module.globals) if (global.isObject) global.relocations.firstOrNull { it.offset == 0 }?.let { roots.add(it.target) }
        for (filled in program.fields.contents.values) for (content in filled) content.target?.let { typeOf(it) }?.let { contentOf(content.slot.number).add(it) }
    }

    fun isShared(type: Int): Boolean = type in shared

    fun isAcyclic(type: Int): Boolean = type !in closure(successors(type))

    private fun closure(start: Set<Int>): Set<Int> {
        val result = HashSet(start)
        val pending = ArrayDeque(start)
        while (pending.isNotEmpty()) for (next in successors(pending.removeLast())) if (result.add(next)) pending.addLast(next)
        return result
    }

    private fun successors(type: Int): Set<Int> = if (type == UNKNOWN) leaked else known.getOrPut(type) { fieldsOf(type) }

    private fun fieldsOf(type: Int): Set<Int> {
        val fields = if (type == array) listOf(FieldTable.ELEMENTS) else program.fields.shape(type)?.all.orEmpty().filter { it.representation.isReference }.map { it.number }
        val result = HashSet<Int>()
        for (field in fields) {
            contents[field]?.let(result::addAll)
            if (field in mixed || field != FieldTable.ELEMENTS && !program.fields.isTracked(field)) result.add(UNKNOWN)
        }
        return result
    }

    private fun read(index: Int, function: MirFunction) {
        for (instruction in 0..<function.heads.size) when (function.op(instruction)) {
            MirOp.STORE, MirOp.ATOMIC_EXCHANGE -> store(index, function, function.first[instruction], function.second[instruction])
            MirOp.COMPARE_EXCHANGE -> store(index, function, function.first[instruction], function.third[instruction])
            MirOp.CALL, MirOp.INVOKE -> if (module.functions[function.first[instruction]].name == FILL) {
                put(FieldTable.ELEMENTS, values.types(index, function.extra[function.second[instruction] + 3]))
            }
            else -> Unit
        }
    }

    private fun store(index: Int, function: MirFunction, address: Int, value: Int) {
        if (!FunctionEscapes.isReference(function.type(value))) return
        val types = values.types(index, value)
        val field = FunctionEscapes.fieldAt(function, address)
        if (field == EscapeGraph.UNKNOWN_FIELD || function.type(address) != MirType.REF) roots.addAll(types.toList()) else put(field, types)
    }

    private fun put(field: Int, types: TypeSet) {
        if (types.isUnknown) mixed.add(field) else contentOf(field).addAll(types.toList())
    }

    private fun contentOf(field: Int): HashSet<Int> = contents.getOrPut(field, ::HashSet)

    private fun typeOf(global: Int): Int? = module.globals[global].relocations.firstOrNull { it.offset == 0 }?.target

    private companion object {
        const val UNKNOWN = -1
        const val FILL = "Kotlin_Array_fillImpl"
    }
}
