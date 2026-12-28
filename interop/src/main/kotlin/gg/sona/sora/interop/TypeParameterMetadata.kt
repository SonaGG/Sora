package gg.sona.sora.interop

internal class TypeParameterMetadata(
    val id: Int,
    val name: String,
    val flags: Int,
    val bounds: List<TypeMetadata>,
    val annotations: List<AnnotationMetadata>,
)
