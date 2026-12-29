package gg.sona.sora.lower

internal object HeaderTypes {
    private val UNSIGNED = setOf("kotlin/UByte", "kotlin/UShort", "kotlin/UInt", "kotlin/ULong")

    fun result(type: ForeignType): String = if (type.representation == Representation.UNIT) "void" else of(type)

    fun of(type: ForeignType): String {
        if (type.layout != null) throw UnsupportedFeatureException("Structure in a function with a @CName")
        val prefix = if (type.representation.valueClass?.name in UNSIGNED) "u" else ""
        return when (type.representation.kind) {
            ValueKind.BOOLEAN -> "bool"
            ValueKind.CHAR -> "uint16_t"
            ValueKind.BYTE -> "${prefix}int8_t"
            ValueKind.SHORT -> "${prefix}int16_t"
            ValueKind.INT -> "${prefix}int32_t"
            ValueKind.LONG -> "${prefix}int64_t"
            ValueKind.FLOAT -> "float"
            ValueKind.DOUBLE -> "double"
            else -> "void*"
        }
    }
}
