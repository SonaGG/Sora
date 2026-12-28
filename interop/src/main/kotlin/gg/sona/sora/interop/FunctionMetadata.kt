package gg.sona.sora.interop

internal class FunctionMetadata(
    val flags: Int,
    val name: String,
    val returnType: TypeMetadata,
    val typeParameters: List<TypeParameterMetadata>,
    val receiver: ReceiverMetadata?,
    val parameters: List<ParameterMetadata>,
    val annotations: List<AnnotationMetadata>,
)
