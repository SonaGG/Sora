package gg.sona.sora.interop

internal class AnnotationShape(val names: List<String>, val description: String) {
    companion object {
        private val known = mapOf(
            "kotlin/Deprecated" to of("message" to "kotlin.String", "replaceWith" to "kotlin.ReplaceWith", "level" to "kotlin.DeprecationLevel"),
            "kotlin/ReplaceWith" to of("expression" to "kotlin.String", "imports" to "kotlin.Array<out|kotlin.String>..."),
            "kotlinx.cinterop/ExternalObjCClass" to of("protocolGetter" to "kotlin.String", "binaryName" to "kotlin.String"),
            "kotlinx.cinterop/ObjCMethod" to method(),
            "kotlinx.cinterop/ObjCFactory" to method(),
            "kotlinx.cinterop/ObjCConstructor" to of("initSelector" to "kotlin.String", "designated" to "kotlin.Boolean"),
            "kotlinx.cinterop/UnsafeNumber" to of("actualPlatformTypes" to "kotlin.Array<kotlin.String>"),
            "kotlinx.cinterop.internal/CStruct.VarType" to of("size" to "kotlin.Long", "align" to "kotlin.Int"),
            "kotlinx.cinterop.internal/CStruct.BitField" to of("offset" to "kotlin.Long", "size" to "kotlin.Int"),
            "kotlinx.cinterop.internal/CToKotlinBridge" to of("language" to "kotlin.String", "declaration" to "kotlin.String"),
            "kotlinx.cinterop.internal/KotlinToCBridge" to
                of("language" to "kotlin.String", "impl" to "kotlin.String", "library" to "kotlin.String"),
        )

        fun of(annotation: AnnotationMetadata): AnnotationShape =
            known[annotation.type.toString()] ?: of(*annotation.names.zip(annotation.values.map { typeName(it) }).toTypedArray())

        private fun of(vararg parameters: Pair<String, String>) =
            AnnotationShape(parameters.map { it.first }, parameters.joinToString(";", "<init>(", "){}") { it.second })

        private fun method() = of("selector" to "kotlin.String", "encoding" to "kotlin.String", "isStret" to "kotlin.Boolean")

        private fun typeName(value: ValueMetadata): String = when (value.kind) {
            ValueKind.CLASS -> "${KnownClasses.classReference.qualifiedName}<*>"
            ValueKind.ENUM -> checkNotNull(value.type).qualifiedName
            ValueKind.ANNOTATION -> checkNotNull(value.annotation).type.qualifiedName
            ValueKind.ARRAY -> "kotlin.Array<out|${value.elements.firstOrNull()?.let(::typeName) ?: "kotlin.String"}>..."
            else -> value.primitive.qualifiedName
        }
    }
}
