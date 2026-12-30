package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class Coercion(context: LoweringContext) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val tuples = context.heap.tuples
    private val flow = context.flow

    fun coerce(value: Int, from: Representation, to: Representation): Int = when {
        from == to -> value
        !to.isValue -> Flow.NONE
        from == Representation.UNIT -> builder.objectAddress(program.classes.unitObject)
        to == Representation.REFERENCE -> if (from.isNullable) unlessNull(value, from, to) { box(value, from) } else box(value, from)
        from == Representation.REFERENCE -> if (to.isNullable) unlessNull(value, from, to) { unbox(value, to) } else unbox(value, to)
        from.type == to.type && from.parts == to.parts -> value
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
        if (to.isTuple) tuples.join(slots(to).map { heap.load(value, it) })
        else heap.load(builder.offset(value, ObjectLayout.HEADER_SIZE), to, AliasGroup.BOX)

    private fun box(value: Int, representation: Representation): Int {
        if (representation == Representation.BOOLEAN) {
            val offset = builder.binary(MirOp.MUL, builder.convert(MirOp.ZEXT, value, MirType.I64), builder.const(MirType.I64, BoxTable.BOX_SIZE.toLong()))
            val address = builder.binary(MirOp.ADD, builder.addressBits(builder.globalAddress(program.boxes.booleans)), offset)
            return builder.toReference(address, program.classes.box(representation).typeInfo)
        }
        val function = if (program.collects) program.boxes.function(representation) else program.passedBoxes.function(representation)
        return if (function == null) create(value, representation) else builder.call(function, MirType.REF, value)
    }

    fun create(value: Int, representation: Representation, isOwned: Boolean = false): Int {
        val type = program.classes.box(representation)
        val box = heap.allocate(type.typeInfo, type.layout, isOwned)
        if (representation.isTuple) {
            val parts = tuples.parts(value)
            slots(representation).flatMap { it.parts }.forEachIndexed { index, slot -> heap.initialize(box, slot, parts[index]) }
        } else {
            heap.initialize(builder.offset(box, ObjectLayout.HEADER_SIZE), representation, value, AliasGroup.BOX)
        }
        return box
    }

    private fun slots(tuple: Representation): List<FieldSlot> {
        val type = checkNotNull(tuple.valueClass)
        return type.fields.map(program.shapes.of(type)::slot)
    }
}
