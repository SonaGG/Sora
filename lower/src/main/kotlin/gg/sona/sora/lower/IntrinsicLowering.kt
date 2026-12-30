package gg.sona.sora.lower

import gg.sona.sora.mir.FloatPredicate
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class IntrinsicLowering(context: LoweringContext) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow

    fun lower(kind: String, arguments: IntArray, signature: Signature): Int {
        val result = signature.result
        if (arguments.isEmpty()) return constant(kind, result)
        val operand = signature.parameters.first()
        val left = arguments[0]
        val right = arguments.getOrElse(1) { left }
        return when (kind) {
            "IDENTITY", "UNARY_PLUS" -> left
            "PLUS" -> arithmetic(operand, MirOp.ADD, MirOp.FADD, left, right)
            "MINUS" -> arithmetic(operand, MirOp.SUB, MirOp.FSUB, left, right)
            "TIMES" -> arithmetic(operand, MirOp.MUL, MirOp.FMUL, left, right)
            "SIGNED_DIV" -> if (operand.isFloating) builder.binary(MirOp.FDIV, left, right) else divide(left, right, isRemainder = false)
            "SIGNED_REM" -> if (operand.isFloating) builder.binary(MirOp.FREM, left, right) else divide(left, right, isRemainder = true)
            "INC" -> step(operand, MirOp.ADD, MirOp.FADD, left)
            "DEC" -> step(operand, MirOp.SUB, MirOp.FSUB, left)
            "UNARY_MINUS" -> if (operand.isFloating) builder.negate(left) else builder.binary(MirOp.SUB, zero(left), left)
            "AND" -> builder.binary(MirOp.AND, left, right)
            "OR" -> builder.binary(MirOp.OR, left, right)
            "XOR" -> builder.binary(MirOp.XOR, left, right)
            "INV" -> builder.binary(MirOp.XOR, left, builder.const(operand.type, -1))
            "NOT" -> builder.binary(MirOp.XOR, left, builder.const(MirType.I1, 1))
            "SHL" -> shift(MirOp.SHL, left, right)
            "SHR" -> shift(MirOp.ASHR, left, right)
            "USHR" -> shift(MirOp.LSHR, left, right)
            "SIGNED_COMPARE_TO" -> compareTo(IntPredicate.SLT, operand, left, right)
            "UNSIGNED_COMPARE_TO" -> compareTo(IntPredicate.ULT, operand, left, right)
            "ARE_EQUAL_BY_VALUE" -> builder.compare(IntPredicate.EQ, left, right)
            "IEEE_754_EQUALS" -> builder.compare(FloatPredicate.OEQ, left, right)
            "REINTERPRET" -> if (operand.type == result.type) left else convert(MirOp.BITCAST, left, result.type)
            "SIGN_EXTEND" -> convert(MirOp.SEXT, left, result.type)
            "ZERO_EXTEND" -> convert(MirOp.ZEXT, left, result.type)
            "INT_TRUNCATE" -> convert(MirOp.TRUNC, left, result.type)
            "SIGNED_TO_FLOAT" -> convert(MirOp.SITOFP, left, result.type)
            "FLOAT_EXTEND" -> convert(MirOp.FPEXT, left, result.type)
            "FLOAT_TRUNCATE" -> convert(MirOp.FPTRUNC, left, result.type)
            "UNSIGNED_TO_FLOAT" -> convert(MirOp.UITOFP, left, result.type)
            "INTEROP_BITS_TO_FLOAT", "INTEROP_BITS_TO_DOUBLE" -> convert(MirOp.BITCAST, left, result.type)
            "INTEROP_READ_PRIMITIVE" -> builder.load(result.type, right, result.alignment)
            "INTEROP_WRITE_PRIMITIVE" -> Flow.NONE.also { builder.store(right, arguments.last(), signature.parameters.last().alignment) }
            "INTEROP_NATIVE_PTR_PLUS_LONG" -> builder.index(left, right, 1)
            "INTEROP_NATIVE_PTR_TO_LONG" -> builder.addressBits(left)
            "EXTRACT_ELEMENT" -> element(left, right, result)
            else -> throw UnsupportedFeatureException("Intrinsic $kind")
        }
    }

    private fun element(vector: Int, index: Int, result: Representation): Int {
        val count = builder.const(MirType.I32, (ValueKind.VECTOR.size / result.size).toLong())
        val isInside = flow.split(builder.compare(IntPredicate.ULT, index, count))
        val inside = flow.join()
        flow.jump(inside)
        flow.enterFalse(isInside)
        flow.fail(program.throwers.of("IndexOutOfBoundsException"))
        flow.place(inside)
        return builder.call(program.runtime.vectorElement(result.type), result.type, vector, index)
    }

    private fun constant(kind: String, result: Representation): Int = when (kind) {
        "INTEROP_GET_NATIVE_NULL_PTR" -> builder.nullRef(result.type)
        "INTEROP_GET_POINTER_SIZE" -> builder.const(result.type, Long.SIZE_BYTES.toLong())
        "CREATE_EMPTY_STRING" -> builder.objectAddress(program.string(""))
        "THE_UNIT_INSTANCE" -> if (result.isValue) builder.objectAddress(program.classes.unitObject) else Flow.NONE
        else -> throw UnsupportedFeatureException("Intrinsic $kind")
    }

    private fun convert(op: MirOp, value: Int, target: MirType): Int {
        val source = builder.type(value)
        val constant = builder.constantOf(value)?.let { ConstantFolder.convert(op, source, target, ConstantFolder.normalize(source, it)) }
        return if (constant != null) builder.const(target, constant) else builder.convert(op, value, target)
    }

    private fun zero(like: Int): Int = builder.const(builder.type(like), 0)

    private fun arithmetic(operand: Representation, integer: MirOp, floating: MirOp, left: Int, right: Int): Int =
        builder.binary(if (operand.isFloating) floating else integer, left, right)

    private fun step(operand: Representation, integer: MirOp, floating: MirOp, value: Int): Int {
        val one = when (operand.type) {
            MirType.F32 -> 1f.toRawBits().toLong()
            MirType.F64 -> 1.0.toRawBits()
            else -> 1
        }
        return arithmetic(operand, integer, floating, value, builder.const(operand.type, one))
    }

    private fun divide(left: Int, right: Int, isRemainder: Boolean): Int {
        val type = builder.type(left)
        val op = if (isRemainder) MirOp.SREM else MirOp.SDIV
        val constant = builder.constantOf(right)
        if (constant != null && constant != 0L && constant != -1L) return builder.binary(op, left, right)
        val isZero = flow.split(builder.compare(IntPredicate.EQ, right, zero(right)))
        flow.fail(program.throwers.of("ArithmeticException"))
        flow.enterFalse(isZero)
        val isNegation = builder.compare(IntPredicate.EQ, right, builder.const(type, -1))
        val divisor = builder.select(isNegation, builder.const(type, 1), right)
        val quotient = builder.binary(op, left, divisor)
        return if (isRemainder) quotient else builder.select(isNegation, builder.binary(MirOp.SUB, zero(left), left), quotient)
    }

    private fun shift(op: MirOp, value: Int, amount: Int): Int {
        val type = builder.type(value)
        val mask = if (type == MirType.I64) Long.SIZE_BITS - 1 else Int.SIZE_BITS - 1
        val masked = builder.binary(MirOp.AND, amount, builder.const(MirType.I32, mask.toLong()))
        return builder.binary(op, value, if (type == MirType.I64) builder.convert(MirOp.ZEXT, masked, type) else masked)
    }

    private fun compareTo(less: IntPredicate, operand: Representation, left: Int, right: Int): Int {
        if (operand.isFloating) throw UnsupportedFeatureException("Floating-point compareTo")
        val greater = builder.compare(IntPredicate.NE, left, right)
        val whenNotLess = builder.convert(MirOp.ZEXT, greater, MirType.I32)
        return builder.select(builder.compare(less, left, right), builder.const(MirType.I32, -1), whenNotLess)
    }
}
