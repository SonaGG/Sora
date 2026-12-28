package gg.sona.sora.lower

internal class ShapeTable(private val program: ProgramLowering) {
    private val shapes = HashMap<Declaration, ClassShape>()

    fun of(type: Declaration): ClassShape = shapes[type] ?: run {
        val fields = ArrayList<Pair<Any, Representation>>()
        if (type.classFlags.isInner) fields.add(OuterInstance to Representation.REFERENCE)
        if (type.isLocal) program.captures.of(type).mapTo(fields) { it.symbol to it.representation }
        type.fields.mapTo(fields) { it to program.types.ofField(it) }
        ClassShape(type.uniqueName, program.resolver.superclass(type)?.let(::of), fields).also { shapes[type] = it }
    }
}
