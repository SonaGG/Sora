package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.FloatPredicate
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class BuiltinLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow

    fun lower(name: String, node: Int): Int {
        val arguments = context.children(node, Slot.ARGUMENTS)
        val result = function.representation(node)
        return when (name) {
            "CHECK_NOT_NULL" -> requireNotNull(arguments[0], result)
            "noWhenBranchMatchedException" -> fail("NoWhenBranchMatchedException")
            "THROW_CCE" -> fail("ClassCastException")
            "THROW_ISE" -> fail("IllegalStateException")
            "dataClassArrayMemberToString" -> arrayMember(arguments.single(), result, program.known::contentToString)
            "dataClassArrayMemberHashCode" -> arrayMember(arguments.single(), result, program.known::contentHashCode)
            else -> function.coerce(comparison(name, arguments), Representation.BOOLEAN, result)
        }
    }

    private fun arrayMember(argument: Int, result: Representation, operation: (String) -> Declaration): Int {
        val callee = operation(checkNotNull(program.types.className(context.scope, tree[argument, Slot.TYPE])) { "Unknown array type" })
        val signature = program.signature(callee)
        val value = function.lower(argument, signature.parameters.single())
        if (!flow.isReachable) return Flow.NONE
        return function.coerce(flow.call(program.function(callee), signature.result.type, value), signature.result, result)
    }

    private fun fail(exception: String): Int {
        flow.fail(program.throwers.of(exception))
        return Flow.NONE
    }

    private fun requireNotNull(argument: Int, result: Representation): Int {
        val representation = function.representation(argument)
        val value = function.lower(argument, representation)
        if (!flow.isReachable) return Flow.NONE
        if (representation.isValue && (representation.isReference || representation.isNullable)) {
            val done = flow.join()
            val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef(representation.type)))
            fail("NullPointerException")
            flow.enterFalse(isNull)
            flow.jump(done)
            flow.place(done)
        }
        return function.coerce(value, representation, result)
    }

    private fun comparison(name: String, arguments: List<Int>): Int = when (name) {
        "less" -> compare(IntPredicate.SLT, FloatPredicate.OLT, arguments)
        "lessOrEqual" -> compare(IntPredicate.SLE, FloatPredicate.OLE, arguments)
        "greater" -> compare(IntPredicate.SGT, FloatPredicate.OGT, arguments)
        "greaterOrEqual" -> compare(IntPredicate.SGE, FloatPredicate.OGE, arguments)
        "ieee754equals" -> floatingEquality(arguments)
        "EQEQ" -> equality(arguments, byIdentity = false)
        "EQEQEQ" -> equality(arguments, byIdentity = true)
        else -> throw UnsupportedFeatureException("Built-in $name")
    }

    private fun compare(integer: IntPredicate, floating: FloatPredicate, arguments: List<Int>): Int {
        val representation = operandType(arguments)
        val left = function.lower(arguments[0], representation)
        val right = function.lower(arguments[1], representation)
        return when {
            !flow.isReachable -> Flow.NONE
            representation.isFloating -> builder.compare(floating, left, right)
            else -> builder.compare(integer, left, right)
        }
    }

    private fun operandType(arguments: List<Int>): Representation =
        arguments.firstNotNullOfOrNull { program.types.primitive(context.scope, tree[it, Slot.TYPE]) }
            ?: throw UnsupportedFeatureException("Comparison of boxed numbers")

    private fun floatingEquality(arguments: List<Int>): Int {
        if (arguments.all { function.representation(it).isPrimitive }) return compare(IntPredicate.EQ, FloatPredicate.OEQ, arguments)
        val type = operandType(arguments)
        val left = function.lower(arguments[0], Representation.REFERENCE)
        val right = function.lower(arguments[1], Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val result = flow.join(Representation.BOOLEAN)
        val isSame = builder.compare(IntPredicate.EQ, left, right)
        val leftIsNull = builder.compare(IntPredicate.EQ, left, builder.nullRef())
        val rightIsNull = builder.compare(IntPredicate.EQ, right, builder.nullRef())
        val anyIsNull = flow.split(builder.binary(MirOp.OR, leftIsNull, rightIsNull))
        flow.jump(result, isSame)
        flow.enterFalse(anyIsNull)
        val values = listOf(left, right).map { function.coerce(it, Representation.REFERENCE, type) }
        flow.jump(result, builder.compare(FloatPredicate.OEQ, values[0], values[1]))
        return flow.place(result)
    }

    private fun equality(arguments: List<Int>, byIdentity: Boolean): Int {
        val representations = arguments.map(function::representation)
        val isNull = arguments.map(::isNull)
        val shared = when {
            isNull[1] && representations[0].isNullable -> representations[0]
            isNull[0] && representations[1].isNullable -> representations[1]
            representations[0] == representations[1] && representations[0].isValue -> representations[0]
            else -> Representation.REFERENCE
        }
        val left = operand(arguments[0], shared, isNull[0])
        val right = operand(arguments[1], shared, isNull[1])
        if (!flow.isReachable) return Flow.NONE
        if (shared.isFloating) return totalEquality(left, right, shared)
        val isEntry = arguments.any { tree.kind(it) == NodeKind.GET_ENUM_VALUE }
        if (byIdentity || shared.isPrimitive || isEntry || isNull.any { it }) return builder.compare(IntPredicate.EQ, left, right)
        return structuralEquality(left, right)
    }

    private fun operand(node: Int, representation: Representation, isNull: Boolean): Int = when {
        isNull -> builder.nullRef(representation.type)
        tree.kind(node) == NodeKind.GET_ENUM_VALUE -> function.enumEntry(node)
        else -> function.lower(node, representation)
    }

    private fun totalEquality(left: Int, right: Int, operand: Representation): Int {
        val bits = if (operand.kind == ValueKind.DOUBLE) MirType.I64 else MirType.I32
        val leftBits = builder.convert(MirOp.BITCAST, left, bits)
        val isSame = builder.compare(IntPredicate.EQ, leftBits, builder.convert(MirOp.BITCAST, right, bits))
        val isUnordered = builder.binary(MirOp.AND, builder.compare(FloatPredicate.UNE, left, left), builder.compare(FloatPredicate.UNE, right, right))
        return builder.binary(MirOp.OR, isSame, isUnordered)
    }

    private fun structuralEquality(left: Int, right: Int): Int {
        val result = flow.join(Representation.BOOLEAN)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, left, builder.nullRef()))
        flow.jump(result, builder.compare(IntPredicate.EQ, right, builder.nullRef()))
        flow.enterFalse(isNull)
        flow.jump(result, flow.call(program.dispatch.selector(program.known.equals).index, MirType.I1, left, right))
        return flow.place(result)
    }

    private fun isNull(node: Int): Boolean =
        tree.kind(node) == NodeKind.CONST && tree[node, Slot.CONST_KIND] == ConstKind.NULL.ordinal
}
