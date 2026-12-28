package gg.sona.sora.interop

internal class PropertyMetadata(
    val flags: Int,
    val name: String,
    val type: TypeMetadata,
    val receiver: ReceiverMetadata?,
    val getter: AccessorMetadata,
    val setter: AccessorMetadata?,
    val value: ValueMetadata?,
    val annotations: List<AnnotationMetadata>,
)
