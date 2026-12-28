package gg.sona.sora.interop

internal class ParameterMetadata(
    val flags: Int,
    val name: String,
    val type: TypeMetadata,
    val elementType: TypeMetadata?,
    val annotations: List<AnnotationMetadata>,
)
