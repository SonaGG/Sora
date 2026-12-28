package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder

internal class Coercion(private val program: ProgramLowering, private val builder: MirBuilder, private val heap: HeapEmitter) {
    fun coerce(value: Int, from: Representation, to: Representation): Int = when {
        from == to -> value
        to == Representation.UNIT || to == Representation.NOTHING || from == Representation.NOTHING -> Flow.NONE
        from == Representation.UNIT -> builder.objectAddress(program.classes.unitObject)
        to == Representation.REFERENCE -> box(value, from)
        from == Representation.REFERENCE -> builder.load(to.type, builder.offset(value, ObjectLayout.HEADER_SIZE), to.size)
        else -> throw UnsupportedFeatureException("Conversion from $from to $to")
    }

    private fun box(value: Int, representation: Representation): Int {
        val type = program.classes.box(representation)
        val box = heap.allocate(type.typeInfo, type.layout)
        builder.store(builder.offset(box, ObjectLayout.HEADER_SIZE), value, representation.size)
        return box
    }
}
