package gg.sona.sora.lower

import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ForeignMemberLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow

    fun lower(accessor: Declaration, member: ForeignMember, arguments: IntArray): Int {
        val base = arguments[0]
        val isSetter = arguments.size == 2
        val typeNode = if (isSetter) accessor.tree[accessor.parameters[1], Slot.TYPE] else accessor[Slot.TYPE]
        val representation = program.types.representation(accessor.scope, typeNode)
        if (member.isArray || representation.valueClass?.name == ForeignTypes.POINTED) return builder.index(base, offset(member.offset), 1)
        val type = program.foreignTypes.of(accessor.scope, typeNode)
        if (!isSetter) {
            val value = if (member.isBitField) readBits(base, member, type) else read(base, member.offset, type)
            return import(value, type)
        }
        val value = export(arguments[1], type)
        if (member.isBitField) writeBits(base, member, value) else builder.store(address(base, member.offset), value, alignment(member.offset, type.representation.size))
        return Flow.NONE
    }

    private fun offset(value: Long): Int = builder.const(MirType.I64, value)

    private fun address(base: Int, offset: Long): Int = if (offset == 0L) base else builder.index(base, offset(offset), 1)

    private fun alignment(offset: Long, size: Int): Int = if (offset % size == 0L) size else 1

    private fun read(base: Int, offset: Long, type: ForeignType): Int =
        builder.load(type.stored, address(base, offset), alignment(offset, type.representation.size))

    private fun import(value: Int, type: ForeignType): Int =
        if (type.kind == ForeignKind.ENUMERATION) function.enumerationOf(checkNotNull(type.declaration), value)
        else ForeignValues.import(builder, value, type.representation)

    private fun export(value: Int, type: ForeignType): Int {
        if (type.kind != ForeignKind.ENUMERATION) return ForeignValues.export(builder, value, type.representation)
        val getter = program.foreignTypes.value(checkNotNull(type.declaration))
        return flow.call(program.function(getter), type.representation.type, value)
    }

    private fun readBits(base: Int, member: ForeignMember, type: ForeignType): Int {
        val unit = unit(member)
        val loaded = builder.load(ForeignType.register(unit.size), address(base, unit.offset), unit.alignment)
        val width = unit.size.toInt() * Byte.SIZE_BITS
        val isSigned = type.representation.isPlain && type.representation.kind != ValueKind.BOOLEAN
        val raised = shift(MirOp.SHL, loaded, width - unit.shift - member.bitCount)
        return resize(shift(if (isSigned) MirOp.ASHR else MirOp.LSHR, raised, width - member.bitCount), type.stored, isSigned)
    }

    private fun writeBits(base: Int, member: ForeignMember, value: Int) {
        val unit = unit(member)
        val type = ForeignType.register(unit.size)
        val address = address(base, unit.offset)
        val mask = (-1L ushr (Long.SIZE_BITS - member.bitCount)) shl unit.shift
        val kept = builder.binary(MirOp.AND, builder.load(type, address, unit.alignment), builder.const(type, mask.inv()))
        val moved = shift(MirOp.SHL, resize(value, type, isSigned = false), unit.shift)
        val field = builder.binary(MirOp.AND, moved, builder.const(type, mask))
        builder.store(address, builder.binary(MirOp.OR, kept, field), unit.alignment)
    }

    private fun shift(op: MirOp, value: Int, amount: Int): Int =
        if (amount == 0) value else builder.binary(op, value, builder.const(builder.type(value), amount.toLong()))

    private fun resize(value: Int, target: MirType, isSigned: Boolean): Int {
        val source = builder.type(value)
        return when {
            source == target -> value
            source > target -> builder.convert(MirOp.TRUNC, value, target)
            else -> builder.convert(if (isSigned) MirOp.SEXT else MirOp.ZEXT, value, target)
        }
    }

    private fun unit(member: ForeignMember): BitUnit = BitUnit.of(member) ?: throw UnsupportedFeatureException("Packed bit field")
}
