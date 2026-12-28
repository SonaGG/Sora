package gg.sona.sora.interop

internal class AnnotationMetadata(val type: ClassName, val names: List<String>, val values: List<ValueMetadata>) {
    fun argument(name: String): ValueMetadata? = values.getOrNull(names.indexOf(name))

    fun text(name: String): String? = argument(name)?.text
}
