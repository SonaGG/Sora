package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.FloatPredicate
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class BuiltinLowering(
    private val program: ProgramLowering,
    private val function: FunctionLowering,
    private val builder: MirBuilder,
    private val flow: Flow,
) {
    fun requireNotNull(argument: Int): Int {
        val value = function.lower(argument, Representation.REFERENCE)
        if (!flow.isReachable) return Flow.NONE
        val done = flow.join()
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        val exception = builder.objectAddress(program.string("kotlin.NullPointerException"))
        builder.call(program.runtime.fail, MirType.VOID, exception, builder.nullRef())
        builder.unreachable()
        flow.enterFalse(isNull)
        flow.jump(done)
        flow.place(done)
        return value
    }

    fun lower(name: String, tree: IrTree, arguments: List<Int>): Int = when (name) {
        "less" -> compare(IntPredicate.SLT, FloatPredicate.OLT, arguments)
        "lessOrEqual" -> compare(IntPredicate.SLE, FloatPredicate.OLE, arguments)
        "greater" -> compare(IntPredicate.SGT, FloatPredicate.OGT, arguments)
        "greaterOrEqual" -> compare(IntPredicate.SGE, FloatPredicate.OGE, arguments)
        "ieee754equals" -> compare(IntPredicate.EQ, FloatPredicate.OEQ, arguments)
        "EQEQ" -> equality(tree, arguments, byIdentity = false)
        "EQEQEQ" -> equality(tree, arguments, byIdentity = true)
        else -> throw UnsupportedFeatureException("Built-in $name")
    }

    private fun compare(integer: IntPredicate, floating: FloatPredicate, arguments: List<Int>): Int {
        val representation = function.representation(arguments[0])
        if (!representation.isPrimitive || representation != function.representation(arguments[1])) {
            throw UnsupportedFeatureException("Comparison of boxed numbers")
        }
        val left = function.lower(arguments[0], representation)
        val right = function.lower(arguments[1], representation)
        return when {
            !flow.isReachable -> Flow.NONE
            representation.isFloating -> builder.compare(floating, left, right)
            else -> builder.compare(integer, left, right)
        }
    }

    private fun equality(tree: IrTree, arguments: List<Int>, byIdentity: Boolean): Int {
        val representation = function.representation(arguments[0])
        val isPrimitive = representation.isPrimitive && representation == function.representation(arguments[1])
        val operand = if (isPrimitive) representation else Representation.REFERENCE
        val left = function.lower(arguments[0], operand)
        val right = function.lower(arguments[1], operand)
        if (!flow.isReachable) return Flow.NONE
        if (isPrimitive && operand.isFloating) return totalEquality(left, right, operand)
        if (byIdentity || isPrimitive || arguments.any { isNull(tree, it) }) return builder.compare(IntPredicate.EQ, left, right)
        return structuralEquality(left, right)
    }

    private fun totalEquality(left: Int, right: Int, operand: Representation): Int {
        val bits = if (operand == Representation.DOUBLE) MirType.I64 else MirType.I32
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
        flow.jump(result, builder.call(program.dispatch.selector(program.known.equals).index, MirType.I1, left, right))
        return flow.place(result)
    }

    private fun isNull(tree: IrTree, node: Int): Boolean =
        tree.kind(node) == NodeKind.CONST && tree[node, Slot.CONST_KIND] == ConstKind.NULL.ordinal
}
