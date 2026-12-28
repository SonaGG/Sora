package gg.sona.sora.lower

import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ForeignConversions(context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow
    private val frame = ForeignFrame(context)

    fun call(arguments: List<ForeignArgument>, result: ForeignType, emit: (MirType, IntArray) -> Int): Int {
        frame.open(
            usesStack = result.layout != null || arguments.any { it.type.kind in STACKED },
            usesScope = arguments.any { it.representation.isReference && it.type.kind == ForeignKind.REFERENCE },
        )
        val target = result.layout?.let { frame.allocate(it.size) } ?: Flow.NONE
        val values = arguments.mapTo(ArrayList()) { promote(it, export(it)) }
        if (result.isIndirect) values.add(0, target)
        val value = emit(if (result.isIndirect) MirType.VOID else result.stored, values.toIntArray())
        if (result.layout != null && !result.isIndirect) builder.store(target, value, 1)
        val imported = import(if (result.layout == null) value else target, result)
        frame.close()
        return imported
    }

    fun callback(target: Declaration, signature: Signature, types: ForeignSignature) {
        frame.open(usesStack = types.result.layout != null || types.parameters.any { it.layout != null }, usesScope = false)
        val first = if (types.result.isIndirect) 1 else 0
        val arguments = IntArray(types.parameters.size) { index ->
            val type = types.parameters[index]
            val value = builder.parameter(first + index)
            function.coerce(import(if (type.layout == null || type.isIndirect) value else spill(value, type), type), type.managed, signature.parameters[index])
        }
        val value = flow.call(program.function(target), signature.result.type, *arguments)
        if (!flow.isReachable) return
        val result = types.result
        val managed = if (result.managed == Representation.UNIT) Flow.NONE else function.coerce(value, signature.result, result.managed)
        val exported = when {
            managed == Flow.NONE -> Flow.NONE
            result.isIndirect -> builder.parameter(0).also { place(managed, it) }
            else -> export(ForeignArgument(result, managed, result.managed))
        }
        frame.close()
        function.returnValue(exported)
    }

    private fun spill(value: Int, type: ForeignType): Int =
        frame.allocate(checkNotNull(type.layout).size).also { builder.store(it, value, 1) }

    private fun export(argument: ForeignArgument): Int = when (argument.type.kind) {
        ForeignKind.VALUE -> ForeignValues.export(builder, argument.value, argument.representation)
        ForeignKind.ENUMERATION -> enumerationValue(argument.type, argument.value)
        ForeignKind.TEXT -> frame.text(argument.value)
        ForeignKind.WIDE_TEXT -> frame.wideText(argument.value)
        ForeignKind.REFERENCE -> if (argument.representation.isReference) frame.pointer(argument.value) else argument.value
        ForeignKind.STRUCTURE -> {
            val pointer = frame.allocate(checkNotNull(argument.type.layout).size)
            place(argument.value, pointer)
            if (argument.type.isIndirect) pointer else builder.load(argument.type.stored, pointer, 1)
        }
    }

    fun enumerationValue(type: ForeignType, value: Int): Int {
        val getter = program.foreignTypes.value(checkNotNull(type.declaration))
        return flow.call(program.function(getter), type.representation.type, value)
    }

    private fun place(value: Int, pointer: Int) {
        flow.call(program.dispatch.selector(placement).index, MirType.PTR, value, pointer)
    }

    private fun promote(argument: ForeignArgument, value: Int): Int {
        if (!argument.isVariadic) return value
        return when (builder.type(value)) {
            MirType.F32 -> builder.convert(MirOp.FPEXT, value, MirType.F64)
            MirType.I8, MirType.I16 -> {
                val isSigned = argument.type.representation.isPlain && argument.type.representation.kind != ValueKind.BOOLEAN
                builder.convert(if (isSigned) MirOp.SEXT else MirOp.ZEXT, value, MirType.I32)
            }
            else -> value
        }
    }

    private fun import(value: Int, type: ForeignType): Int = when (type.kind) {
        ForeignKind.ENUMERATION -> function.enumerationOf(checkNotNull(type.declaration), value)
        ForeignKind.STRUCTURE -> {
            val layout = checkNotNull(type.layout)
            val size = builder.const(MirType.I64, layout.size)
            flow.call(program.function(readValue), MirType.REF, value, size, builder.const(MirType.I32, layout.alignment))
        }
        else -> if (type.representation == Representation.UNIT) Flow.NONE else ForeignValues.import(builder, value, type.representation)
    }

    private val readValue: Declaration get() = program.resolver.topLevelFunction("kotlinx.cinterop", READ_VALUE)

    private val placement: Declaration
        get() = program.resolver.classNamed("kotlinx.cinterop", "CValues").functions.first { it.name == "kotlinx.cinterop/CValues.place" }

    private companion object {
        const val READ_VALUE = "readValue@kotlinx.cinterop.CPointed(kotlin.Long;kotlin.Int){0\u00A7<kotlinx.cinterop.CVariable>}"
        val STACKED = setOf(ForeignKind.TEXT, ForeignKind.WIDE_TEXT, ForeignKind.STRUCTURE)
    }
}
