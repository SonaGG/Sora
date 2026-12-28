package gg.sona.sora.interop

internal class ConstructorMetadata(val flags: Int, val parameters: List<ParameterMetadata>, val annotations: List<AnnotationMetadata>) {
    val isPrimary: Boolean get() = flags ushr SECONDARY and 1 == 0

    private companion object {
        const val SECONDARY = 4
    }
}
