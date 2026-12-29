package gg.sona.sora.lower

import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import gg.sona.sora.mir.ParameterCopy

internal class ForeignConversions(context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow
    private val frame = ForeignFrame(context)
    private val convention = program.abi.convention

    fun call(arguments: List<ForeignArgument>, result: ForeignType, emit: (MirType, IntArray) -> Int): Int {
        frame.open(
            usesStack = result.layout != null || arguments.any { it.type.kind in STACKED },
            usesScope = arguments.any { it.representation.isReference && it.type.kind == ForeignKind.REFERENCE },
        )
        val passing = convention.passing(arguments.map { it.type }, result)
        val target = result.layout?.let { frame.allocate(it.size) } ?: Flow.NONE
        val values = ArrayList<Int>()
        if (passing.hasTarget) values.add(if (convention.marksTarget) builder.byValue(target, sizeOf(result), ParameterCopy.RESULT_TARGET) else target)
        arguments.forEachIndexed { index, argument ->
            val value = export(argument)
            if (argument.type.layout == null) values.add(extend(argument, value, argument.isVariadic || convention.extendsIntegers))
            else carry(value, argument.type.layout, passing.parameters[index], values)
        }
        val value = emit(if (passing.hasTarget) MirType.VOID else passing.result.returned, values.toIntArray())
        if (result.layout != null && !passing.hasTarget) builder.store(target, value, 1)
        val imported = import(if (result.layout == null) value else target, result)
        frame.close()
        return imported
    }

    private fun carry(pointer: Int, layout: ForeignLayout, carrier: ForeignCarrier, values: MutableList<Int>) {
        when (carrier.mode) {
            ForeignMode.POINTER -> values.add(pointer)
            ForeignMode.COPY -> values.add(builder.byValue(pointer, Math.toIntExact(layout.size), layout.stackAlignment))
            ForeignMode.DIRECT -> carrier.types.forEachIndexed { index, type -> values.add(builder.load(type, word(pointer, index), 1)) }
        }
    }

    private fun sizeOf(type: ForeignType): Int = Math.toIntExact(checkNotNull(type.layout).size)

    private fun word(pointer: Int, index: Int): Int = if (index == 0) pointer else builder.offset(pointer, index * Long.SIZE_BYTES)

    fun callback(target: Declaration, signature: Signature, types: ForeignSignature, passing: ForeignPassing) {
        frame.open(usesStack = types.result.layout != null || types.parameters.any { it.layout != null }, usesScope = false)
        var next = if (passing.hasTarget) 1 else 0
        val arguments = IntArray(types.parameters.size) { index ->
            val type = types.parameters[index]
            val carrier = passing.parameters[index]
            val value = if (type.layout == null || carrier.mode != ForeignMode.DIRECT) builder.parameter(next) else spill(next, type.layout, carrier)
            next += carrier.types.size
            function.coerce(import(value, type), type.managed, signature.parameters[index])
        }
        val value = flow.call(program.function(target), signature.result.type, *arguments)
        if (!flow.isReachable) return
        val result = types.result
        val managed = if (result.managed == Representation.UNIT) Flow.NONE else function.coerce(value, signature.result, result.managed)
        val exported = when {
            managed == Flow.NONE -> Flow.NONE
            passing.hasTarget -> {
                place(managed, builder.parameter(0))
                if (convention.marksTarget) Flow.NONE else builder.parameter(0)
            }
            else -> exportResult(ForeignArgument(result, managed, result.managed), passing.result)
        }
        frame.close()
        function.returnValue(exported)
    }

    private fun exportResult(result: ForeignArgument, carrier: ForeignCarrier): Int {
        val value = export(result)
        return if (result.type.layout == null) extend(result, value, convention.extendsIntegers) else builder.load(carrier.returned, value, 1)
    }

    private fun spill(first: Int, layout: ForeignLayout, carrier: ForeignCarrier): Int {
        val pointer = frame.allocate(layout.size)
        carrier.types.indices.forEach { builder.store(word(pointer, it), builder.parameter(first + it), 1) }
        return pointer
    }

    private fun export(argument: ForeignArgument): Int = when (argument.type.kind) {
        ForeignKind.VALUE -> ForeignValues.export(builder, argument.value, argument.representation)
        ForeignKind.ENUMERATION -> enumerationValue(argument.type, argument.value)
        ForeignKind.TEXT -> frame.text(argument.value)
        ForeignKind.WIDE_TEXT -> frame.wideText(argument.value)
        ForeignKind.REFERENCE -> if (argument.representation.isReference) frame.pointer(argument.value) else argument.value
        ForeignKind.STRUCTURE -> frame.allocate(checkNotNull(argument.type.layout).size).also { place(argument.value, it) }
    }

    fun enumerationValue(type: ForeignType, value: Int): Int {
        val getter = program.foreignTypes.value(checkNotNull(type.declaration))
        return flow.call(program.function(getter), type.representation.type, value)
    }

    private fun place(value: Int, pointer: Int) {
        flow.call(program.dispatch.selector(placement).index, MirType.PTR, value, pointer)
    }

    private fun extend(argument: ForeignArgument, value: Int, isNeeded: Boolean): Int {
        if (!isNeeded) return value
        return when (builder.type(value)) {
            MirType.F32 -> if (!argument.isVariadic) value else builder.convert(MirOp.FPEXT, value, MirType.F64)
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
