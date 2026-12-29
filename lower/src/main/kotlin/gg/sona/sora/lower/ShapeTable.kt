package gg.sona.sora.lower

internal class ShapeTable(private val program: ProgramLowering) {
    private val shapes = HashMap<Declaration, ClassShape>()

    fun of(type: Declaration): ClassShape = shapes[type] ?: run {
        val fields = ArrayList<Pair<Any, Representation>>()
        if (type.classFlags.isInner) fields.add(OuterInstance to outerInstance(checkNotNull(type.owner)))
        if (type.isLocal) program.captures.of(type).mapTo(fields) { it.symbol to it.representation }
        type.fields.mapTo(fields) { it to program.types.ofField(it) }
        ClassShape(type.uniqueName, program.resolver.superclass(type)?.let(::of), fields, program.fields).also { shapes[type] = it }
    }

    private fun outerInstance(owner: Declaration): Representation =
        if (program.types.isUnboxed(owner)) program.types.ofValueClass(owner) else Representation.REFERENCE
}
