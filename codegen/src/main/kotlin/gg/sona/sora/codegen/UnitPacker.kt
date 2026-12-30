package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.RelocationKind
import gg.sona.sora.mir.SourceTable
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment

class UnitPacker(private val plan: UnitPlan) {
    private val module = plan.module
    private val functions = Numbering(module.functions.size)
    private val globals = Numbering(module.globals.size)
    private val symbols = Numbering(module.symbols.names.size)
    private val writer = PackedWriter()
    private val texts by lazy { module.symbols.names.map(String::encodeToByteArray) }

    fun pack(unit: CodegenUnit, arena: Arena): MemorySegment {
        val defined = unit.functions + unit.copies + unit.bodies
        val data = unit.globals + unit.data
        defined.forEach(functions::of)
        data.forEach(globals::of)
        if (!plan.isSplit) texts.indices.forEach(symbols::of)
        val operands = defined.map { operands(module.functions[it]) }
        val scopes = defined.map { index -> module.functions[index].sources?.let { scopes(it) } }
        for (index in data) {
            for (relocation in module.globals[index].relocations) number(relocation.kind, relocation.target)
        }
        val owner = if (plan.isSplit) plan.units.indexOf(unit) else 0
        writer.word(MAGIC)
        writer.word(VERSION)
        writer.bytes(unit.name.encodeToByteArray())
        writer.word(symbols.members.size)
        symbols.members.forEach { writer.bytes(texts[it]) }
        writer.word(globals.members.size)
        writer.word(functions.members.size)
        globals.members.forEachIndexed { position, index ->
            when {
                position < unit.globals.size -> global(index, if (module.globals[index].isExported || plan.sharesGlobal(index)) EXPORTED_DATA else 0)
                position < data.size -> global(index, EXPORTED_DATA or AVAILABLE_DATA)
                else -> importedGlobal(index)
            }
        }
        functions.members.forEachIndexed { position, index ->
            when {
                position >= defined.size -> importedFunction(index, position, owner)
                position < unit.functions.size -> function(index, operands[position], scopes[position], if (plan.sharesFunction(index)) SHARED else 0)
                position < unit.functions.size + unit.copies.size -> function(index, operands[position], scopes[position], 0)
                else -> function(index, operands[position], scopes[position], AVAILABLE or direction(index, owner))
            }
        }
        functions.clear()
        globals.clear()
        symbols.clear()
        return writer.finish(arena)
    }

    private fun number(kind: RelocationKind, target: Int): Int =
        if (kind == RelocationKind.FUNCTION_32) functions.of(target) else globals.of(target)

    private fun operands(function: MirFunction): IntArray {
        val result = function.first.array().copyOf(function.first.size)
        for (index in result.indices) {
            when (function.op(index)) {
                MirOp.CALL, MirOp.INVOKE, MirOp.FUNCTION_ADDRESS -> result[index] = functions.of(result[index])
                MirOp.GLOBAL_ADDRESS -> result[index] = globals.of(result[index])
                else -> Unit
            }
        }
        return result
    }

    private fun withoutTypes(function: MirFunction): IntArray {
        val result = function.second.array().copyOf(function.second.size)
        for (index in result.indices) if (function.op(index) == MirOp.TO_POINTER) result[index] = 0
        return result
    }

    private fun withoutFields(function: MirFunction): IntArray {
        val result = function.third.array().copyOf(function.third.size)
        for (index in result.indices) if (function.op(index) == MirOp.OFFSET) result[index] = 0
        return result
    }

    private fun scopes(sources: SourceTable): IntArray {
        val result = sources.scopes.array().copyOf(sources.scopes.size)
        for (scope in result.indices step SourceTable.SCOPE_WORDS) {
            result[scope] = symbols.of(result[scope])
            result[scope + 1] = symbols.of(result[scope + 1])
        }
        return result
    }

    private fun global(index: Int, linkage: Int) {
        val global = module.globals[index]
        writer.bytes(plan.globalNames[index])
        writer.word(flags(global) or linkage)
        writer.word(global.alignment)
        writer.bytes(global.bytes)
        writer.word(global.relocations.size)
        for (relocation in global.relocations) {
            writer.word(relocation.offset)
            writer.word(number(relocation.kind, relocation.target))
            writer.word(relocation.kind.ordinal)
        }
    }

    private fun importedGlobal(index: Int) {
        val global = module.globals[index]
        writer.bytes(plan.globalNames[index])
        writer.word(flags(global) or EXPORTED_DATA or IMPORTED_DATA)
        writer.word(global.alignment)
        writer.word(0)
        writer.word(0)
    }

    private fun flags(global: MirGlobal): Int =
        (if (global.isConstant) CONSTANT_DATA else 0) or (if (global.isObject) OBJECT_DATA else 0) or if (global.hasIdentity) IDENTITY_DATA else 0

    private fun function(index: Int, operands: IntArray, scopes: IntArray?, linkage: Int) {
        val function = module.functions[index]
        header(function, plan.functionNames[index], function.flags or linkage)
        writer.words(function.heads)
        writer.words(operands)
        writer.words(withoutTypes(function))
        writer.words(withoutFields(function))
        writer.words(function.blockStarts)
        writer.words(function.extra)
        writer.word(scopes?.size ?: 0)
        val sources = function.sources ?: return
        writer.word(sources.positions.size)
        writer.words(checkNotNull(scopes))
        writer.words(sources.positions)
        writer.words(function.locations)
    }

    private fun importedFunction(index: Int, position: Int, owner: Int) {
        val function = module.functions[index]
        val isForeign = function.flags and FunctionFlag.FOREIGN.mask != 0
        val name = if (isForeign) "${function.name.substringBefore('#')}#$position".encodeToByteArray() else plan.functionNames[index]
        header(function, name, function.flags or direction(index, owner), isImported = true)
        writer.word(0)
    }

    private fun direction(index: Int, owner: Int): Int {
        val isBackward = !module.functions[index].isDeclaration && checkNotNull(plan.functionUnits)[index] < owner
        return if (isBackward) FunctionFlag.BACKWARD.mask else 0
    }

    private fun header(function: MirFunction, name: ByteArray, flags: Int, isImported: Boolean = false) {
        writer.bytes(name)
        writer.word(flags)
        writer.word(function.returnType.ordinal)
        writer.word(function.parameterTypes.size)
        writer.word(function.copies.size)
        writer.word(function.results.size)
        writer.word(if (isImported) 0 else function.heads.size)
        writer.word(if (isImported) 0 else function.blockStarts.size)
        writer.word(if (isImported) 0 else function.extra.size)
        for (type in function.parameterTypes) writer.word(type.ordinal)
        for (copy in function.copies) {
            writer.word(copy.parameter)
            writer.word(copy.size)
            writer.word(copy.alignment)
        }
        for (type in function.results) writer.word(type.ordinal)
    }

    private inline fun IntBuffer.forEach(action: (Int) -> Unit) = forEachIndexed { _, value -> action(value) }

    private inline fun IntBuffer.forEachIndexed(action: (Int, Int) -> Unit) {
        for (index in 0..<size) action(index, this[index])
    }

    private companion object {
        const val MAGIC = 0x534F5241
        const val VERSION = 20
        const val CONSTANT_DATA = 1
        const val EXPORTED_DATA = 2
        const val OBJECT_DATA = 4
        const val IMPORTED_DATA = 8
        const val AVAILABLE_DATA = 16
        const val IDENTITY_DATA = 32
        val SHARED = FunctionFlag.EXPORTED.mask or FunctionFlag.SHARED.mask
        val AVAILABLE = SHARED or FunctionFlag.AVAILABLE.mask
    }
}
