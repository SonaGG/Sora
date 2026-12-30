package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.flattening.ObservedTypes
import gg.sona.sora.mir.FloatPredicate
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class BuiltinLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val equalities = EqualityLowering(context)

    fun lower(name: String, node: Int): Int {
        val arguments = context.children(node, Slot.ARGUMENTS)
        val result = function.representation(node)
        return when (name) {
            "CHECK_NOT_NULL" -> requireNotNull(arguments[0], result)
            "noWhenBranchMatchedException" -> function.fail("NoWhenBranchMatchedException")
            "THROW_CCE" -> function.fail("ClassCastException")
            "THROW_ISE" -> function.fail("IllegalStateException")
            "dataClassArrayMemberToString" -> arrayMember(arguments.single(), result, program.known::contentToString)
            "dataClassArrayMemberHashCode" -> arrayMember(arguments.single(), result, program.known::contentHashCode)
            else -> function.coerce(comparison(name, node, arguments), Representation.BOOLEAN, result)
        }
    }

    private fun arrayMember(argument: Int, result: Representation, operation: (String) -> Declaration): Int {
        val callee = operation(checkNotNull(program.types.className(context.scope, tree[argument, Slot.TYPE])) { "Unknown array type" })
        val signature = program.signature(callee)
        val value = function.lower(argument, signature.parameters.single())
        if (!flow.isReachable) return Flow.NONE
        return function.coerce(flow.call(program.function(callee), signature.result.type, value), signature.result, result)
    }

    private fun requireNotNull(argument: Int, result: Representation): Int {
        val representation = function.representation(argument)
        val value = function.lower(argument, representation)
        if (!flow.isReachable) return Flow.NONE
        if (representation == Representation.REFERENCE || representation.isNullable) {
            val done = flow.join()
            val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef(representation.type)))
            function.fail("NullPointerException")
            flow.enterFalse(isNull)
            flow.jump(done)
            flow.place(done)
        }
        return function.coerce(value, representation, result)
    }

    private fun comparison(name: String, node: Int, arguments: List<Int>): Int = when (name) {
        "less" -> compare(IntPredicate.SLT, FloatPredicate.OLT, operandType(name, node), arguments)
        "lessOrEqual" -> compare(IntPredicate.SLE, FloatPredicate.OLE, operandType(name, node), arguments)
        "greater" -> compare(IntPredicate.SGT, FloatPredicate.OGT, operandType(name, node), arguments)
        "greaterOrEqual" -> compare(IntPredicate.SGE, FloatPredicate.OGE, operandType(name, node), arguments)
        "ieee754equals" -> floatingEquality(operandType(name, node), arguments)
        "EQEQ" -> equality(arguments, byIdentity = false)
        "EQEQEQ" -> equality(arguments, byIdentity = true)
        else -> throw UnsupportedFeatureException("Built-in $name")
    }

    private fun operandType(name: String, node: Int): Representation =
        ComparisonOperands.of(context.source.hash(context.symbol(node))) ?: throw UnsupportedFeatureException("Built-in $name")

    private fun compare(integer: IntPredicate, floating: FloatPredicate, representation: Representation, arguments: List<Int>): Int {
        val left = function.lower(arguments[0], representation)
        val right = function.lower(arguments[1], representation)
        return when {
            !flow.isReachable -> Flow.NONE
            representation.isFloating -> builder.compare(floating, left, right)
            else -> builder.compare(integer, left, right)
        }
    }

    private fun floatingEquality(type: Representation, arguments: List<Int>): Int {
        if (arguments.all { function.representation(it).isPrimitive }) return compare(IntPredicate.EQ, FloatPredicate.OEQ, type, arguments)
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
        val boxed = representations.indexOfFirst { it == Representation.REFERENCE }
        if (!byIdentity && isNull.none { it } && boxed >= 0 && representations[1 - boxed].isPrimitive && !representations[1 - boxed].isNullable) {
            return boxedEquality(arguments, boxed, representations[1 - boxed])
        }
        val shared = when {
            representations.any { it.kind == ValueKind.VECTOR } -> Representation.REFERENCE
            !byIdentity && isNull.none { it } && representations.any { it.valueClass?.let(program.types::comparesByValue) == false } -> Representation.REFERENCE
            isNull[1] && representations[0].isNullable -> representations[0]
            isNull[0] && representations[1].isNullable -> representations[1]
            representations[0] == representations[1] && representations[0].isValue -> representations[0]
            else -> Representation.REFERENCE
        }
        val left = operand(arguments[0], shared, isNull[0])
        val right = operand(arguments[1], shared, isNull[1])
        if (!flow.isReachable) return Flow.NONE
        if (shared.isFloating || shared.isTuple) return equalities.compare(left, right, shared)
        val isEntry = arguments.any { tree.kind(it) == NodeKind.GET_ENUM_VALUE }
        if (byIdentity && context.container?.let(::isDataMember) == true) return builder.compare(IntPredicate.EQ, left, right).also { builder.mark(it, ObservedTypes.SHORTCUT) }
        if (byIdentity && program.survey != null) {
            val types = arguments.map { program.types.declaration(context.scope, tree[it, Slot.TYPE]) }
            return builder.compare(IntPredicate.EQ, left, right).also { builder.mark(it, program.survey.comparisons.add(types)) }
        }
        if (byIdentity || shared.isPrimitive || isEntry || isNull.any { it }) return builder.compare(IntPredicate.EQ, left, right)
        return equalities.compare(left, right, Representation.REFERENCE)
    }

    private fun boxedEquality(arguments: List<Int>, boxed: Int, primitive: Representation): Int {
        val isSameType = program.types.primitive(context.scope, tree[arguments[boxed], Slot.TYPE]) == primitive
        val compared = if (isSameType) primitive else Representation.REFERENCE
        val first = function.lower(arguments[0], if (boxed == 0) Representation.REFERENCE else compared)
        val reference = if (boxed == 0) first else function.lower(arguments[1], Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val result = flow.join(Representation.BOOLEAN)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, reference, builder.nullRef()))
        flow.jump(result, builder.const(MirType.I1, 0))
        flow.enterFalse(isNull)
        val other = if (boxed == 0) function.lower(arguments[1], compared) else first
        if (flow.isReachable) {
            val value = function.coerce(reference, Representation.REFERENCE, compared)
            flow.jump(result, if (boxed == 0) equalities.compare(value, other, compared) else equalities.compare(other, value, compared))
        }
        return flow.place(result)
    }

    private fun operand(node: Int, representation: Representation, isNull: Boolean): Int = when {
        isNull -> builder.nullRef(representation.type)
        tree.kind(node) == NodeKind.GET_ENUM_VALUE -> function.enumEntry(node)
        else -> function.lower(node, representation)
    }

    private fun isDataMember(function: Declaration): Boolean =
        function[Slot.ORIGIN].let { it != IrTree.NONE && function.source.string(it) == "GENERATED_DATA_CLASS_MEMBER" }

    private fun isNull(node: Int): Boolean =
        tree.kind(node) == NodeKind.CONST && tree[node, Slot.CONST_KIND] == ConstKind.NULL.ordinal
}
