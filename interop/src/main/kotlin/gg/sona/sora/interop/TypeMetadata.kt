package gg.sona.sora.interop

internal class TypeMetadata(
    val type: ClassName?,
    val parameter: Int,
    val isNullable: Boolean,
    val arguments: List<ArgumentMetadata>,
    val annotations: List<AnnotationMetadata>,
) {
    companion object {
        fun of(type: ClassName, vararg arguments: TypeMetadata): TypeMetadata =
            TypeMetadata(type, 0, isNullable = false, arguments.map { ArgumentMetadata(Projection.INVARIANT, it) }, emptyList())
    }
}
