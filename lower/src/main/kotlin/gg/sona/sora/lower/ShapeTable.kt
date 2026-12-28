package gg.sona.sora.lower

internal class ShapeTable(private val resolver: Resolver, private val types: TypeMapper) {
    private val shapes = HashMap<Declaration, ClassShape>()

    fun of(type: Declaration): ClassShape = shapes[type] ?: run {
        val fields = type.fields.map { it as Declaration? to types.ofField(it) }
        val outer = if (type.classFlags.isInner) listOf(null to Representation.REFERENCE) else emptyList()
        ClassShape(type.name, resolver.superclass(type)?.let(::of), outer + fields).also { shapes[type] = it }
    }
}
