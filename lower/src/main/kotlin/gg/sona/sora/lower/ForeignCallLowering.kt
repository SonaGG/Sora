package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ForeignCallLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow

    fun lower(node: Int, callee: Declaration, symbol: String): Int {
        val nodes = context.children(node, Slot.ARGUMENTS)
        val arguments = ArrayList<ForeignArgument>()
        callee.parameters.forEachIndexed { index, parameter ->
            if (callee.tree[parameter, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE) {
                if (!lowerVariadic(nodes.getOrNull(index), arguments)) return Flow.NONE
            } else {
                arguments.add(argument(nodes[index], program.foreignTypes.ofParameter(callee, parameter)) ?: return Flow.NONE)
            }
        }
        val result = program.foreignTypes.of(callee.scope, callee[Slot.TYPE])
        return function.coerce(call(callee, symbol, arguments, result), managed(result), function.representation(node))
    }

    fun lowerBody(callee: Declaration, symbol: String, signature: Signature) {
        val arguments = callee.parameters.mapIndexed { index, parameter ->
            if (callee.tree[parameter, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE) throw UnsupportedFeatureException("Reference to a variadic C function")
            ForeignArgument(program.foreignTypes.ofParameter(callee, parameter), builder.parameter(index), signature.parameters[index])
        }
        val result = program.foreignTypes.of(callee.scope, callee[Slot.TYPE])
        function.returnValue(function.coerce(call(callee, symbol, arguments, result), managed(result), signature.result))
    }

    private fun managed(type: ForeignType): Representation = if (type.kind == ForeignKind.VALUE) type.representation else Representation.REFERENCE

    private fun argument(node: Int, type: ForeignType, isVariadic: Boolean = false): ForeignArgument? {
        val actual = function.representation(node)
        val isPointer = type.kind == ForeignKind.REFERENCE && actual.kind == ValueKind.POINTER
        val representation = if (isPointer) actual else managed(type)
        val value = function.lower(node, representation)
        return if (flow.isReachable) ForeignArgument(type, value, representation, isVariadic) else null
    }

    private fun lowerVariadic(node: Int?, arguments: MutableList<ForeignArgument>): Boolean {
        if (node == null || tree.kind(node) == NodeKind.MISSING) return true
        for (element in context.children(node, Slot.ELEMENTS)) {
            if (tree.kind(element) == NodeKind.SPREAD) throw UnsupportedFeatureException("Spread argument of a variadic C function")
            val expression = withoutCasts(element)
            arguments.add(argument(expression, variadicType(expression), isVariadic = true) ?: return false)
        }
        return true
    }

    private fun variadicType(node: Int): ForeignType = when {
        tree.kind(node) == NodeKind.CONST && !function.representation(node).isPrimitive && isNull(node) ->
            ForeignType(ForeignKind.REFERENCE, Representation.POINTER)
        program.types.className(context.scope, tree[node, Slot.TYPE]) == "kotlin/String" -> ForeignType(ForeignKind.TEXT, Representation.POINTER)
        else -> program.foreignTypes.of(context.scope, tree[node, Slot.TYPE])
    }

    private fun isNull(node: Int): Boolean = tree[node, Slot.CONST_KIND] == ConstKind.NULL.ordinal

    private fun withoutCasts(node: Int): Int {
        var expression = node
        while (tree.kind(expression) == NodeKind.TYPE_OPERATOR && tree[expression, Slot.OPERATOR] == TypeOperator.IMPLICIT_CAST.ordinal) {
            expression = tree[expression, Slot.VALUE]
        }
        return expression
    }

    private fun call(callee: Declaration, symbol: String, arguments: List<ForeignArgument>, result: ForeignType): Int {
        val frame = ForeignFrame(context)
        frame.open(
            usesStack = result.layout != null || arguments.any { it.type.kind == ForeignKind.TEXT || it.type.kind == ForeignKind.WIDE_TEXT },
            usesScope = arguments.any { it.representation.isReference && (it.type.kind == ForeignKind.REFERENCE || it.type.layout != null) },
        )
        val target = result.layout?.let { frame.allocate(it.size) } ?: Flow.NONE
        val values = arguments.mapTo(ArrayList()) { promote(it, export(it, frame)) }
        if (result.isIndirect) values.add(0, target)
        val resultType = if (result.isIndirect) MirType.VOID else result.stored
        val foreign = program.foreignFunctions.of(symbol, callee.source.library, values.map(builder::type), resultType)
        val value = flow.call(foreign, resultType, *values.toIntArray())
        val imported = import(value, target, result)
        frame.close()
        return imported
    }

    private fun export(argument: ForeignArgument, frame: ForeignFrame): Int = when (argument.type.kind) {
        ForeignKind.VALUE -> ForeignValues.export(builder, argument.value, argument.representation)
        ForeignKind.ENUMERATION -> enumerationValue(argument)
        ForeignKind.TEXT -> frame.text(argument.value)
        ForeignKind.WIDE_TEXT -> frame.wideText(argument.value)
        ForeignKind.REFERENCE -> if (argument.representation.isReference) frame.pointer(argument.value) else argument.value
        ForeignKind.STRUCTURE -> {
            val pointer = frame.pointer(argument.value)
            val size = checkNotNull(argument.type.layout).size
            if (argument.type.isIndirect) pointer else builder.load(ForeignType.register(size), pointer, 1)
        }
    }

    private fun enumerationValue(argument: ForeignArgument): Int {
        val getter = program.foreignTypes.value(checkNotNull(argument.type.declaration))
        return flow.call(program.function(getter), argument.type.representation.type, argument.value)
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

    private fun import(value: Int, target: Int, type: ForeignType): Int = when (type.kind) {
        ForeignKind.ENUMERATION -> function.enumerationOf(checkNotNull(type.declaration), value)
        ForeignKind.STRUCTURE -> {
            val layout = checkNotNull(type.layout)
            if (!type.isIndirect) builder.store(target, value, 1)
            val size = builder.const(MirType.I64, layout.size)
            flow.call(program.function(readValue), MirType.REF, target, size, builder.const(MirType.I32, layout.alignment))
        }
        else -> if (type.representation == Representation.UNIT) Flow.NONE else ForeignValues.import(builder, value, type.representation)
    }

    private val readValue: Declaration get() = program.resolver.topLevelFunction("kotlinx.cinterop", READ_VALUE)

    private companion object {
        const val READ_VALUE = "readValue@kotlinx.cinterop.CPointed(kotlin.Long;kotlin.Int){0\u00A7<kotlinx.cinterop.CVariable>}"
    }
}
