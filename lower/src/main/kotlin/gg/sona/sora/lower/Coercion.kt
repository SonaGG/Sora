package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class Coercion(context: LoweringContext) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun coerce(value: Int, from: Representation, to: Representation): Int = when {
        from == to -> value
        !to.isValue -> Flow.NONE
        from == Representation.UNIT -> builder.objectAddress(program.classes.unitObject)
        to == Representation.REFERENCE -> if (from.isNullable) unlessNull(value, from, to) { box(value, from) } else box(value, from)
        from == Representation.REFERENCE -> if (to.isNullable) unlessNull(value, from, to) { unbox(value, to) } else unbox(value, to)
        from.type == to.type -> value
        else -> throw UnsupportedFeatureException("Conversion from ${from.kind} to ${to.kind}")
    }

    private inline fun unlessNull(value: Int, from: Representation, to: Representation, convert: () -> Int): Int {
        val result = flow.join(to)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef(from.type)))
        flow.jump(result, builder.nullRef(to.type))
        flow.enterFalse(isNull)
        flow.jump(result, convert())
        return flow.place(result)
    }

    private fun unbox(value: Int, to: Representation): Int =
        heap.load(builder.offset(value, ObjectLayout.HEADER_SIZE), to, AliasGroup.BOX)

    private fun box(value: Int, representation: Representation): Int {
        if (representation == Representation.BOOLEAN) {
            val offset = builder.binary(MirOp.MUL, builder.convert(MirOp.ZEXT, value, MirType.I64), builder.const(MirType.I64, BoxTable.BOX_SIZE.toLong()))
            val address = builder.binary(MirOp.ADD, builder.addressBits(builder.globalAddress(program.boxes.booleans)), offset)
            return builder.toReference(address, program.classes.box(representation).typeInfo)
        }
        program.boxes.function(representation)?.let { return builder.call(it, MirType.REF, value) }
        val type = program.classes.box(representation)
        val box = heap.allocate(type.typeInfo, type.layout)
        heap.initialize(builder.offset(box, ObjectLayout.HEADER_SIZE), representation, value, AliasGroup.BOX)
        return box
    }
}
