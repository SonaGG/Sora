package gg.sona.sora.interop

internal class ClassMetadata(
    val name: ClassName,
    val flags: Int,
    val supertypes: List<TypeMetadata>,
    val constructors: List<ConstructorMetadata>,
    val properties: List<PropertyMetadata>,
    val functions: List<FunctionMetadata>,
    val entries: List<EnumEntryMetadata>,
    val nested: List<String>,
    val annotations: List<AnnotationMetadata>,
) {
    val isObjective: Boolean = annotations.any { it.type == KnownClasses.objectiveClass }

    fun extends(type: ClassName): Boolean = supertypes.any { it.type == type }

    fun annotation(type: ClassName): AnnotationMetadata? = annotations.firstOrNull { it.type == type }
}
