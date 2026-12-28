package gg.sona.sora.interop

internal class ValueMetadata(
    val kind: ValueKind,
    val isUnsigned: Boolean,
    val bits: Long,
    val text: String?,
    val type: ClassName?,
    val annotation: AnnotationMetadata?,
    val elements: List<ValueMetadata>,
) {
    val primitive: ClassName
        get() = when (kind) {
            ValueKind.BYTE -> if (isUnsigned) KnownClasses.unsignedByte else KnownClasses.byte
            ValueKind.SHORT -> if (isUnsigned) KnownClasses.unsignedShort else KnownClasses.short
            ValueKind.INT -> if (isUnsigned) KnownClasses.unsignedInt else KnownClasses.int
            ValueKind.LONG -> if (isUnsigned) KnownClasses.unsignedLong else KnownClasses.long
            ValueKind.CHAR -> KnownClasses.char
            ValueKind.FLOAT -> KnownClasses.float
            ValueKind.DOUBLE -> KnownClasses.double
            ValueKind.BOOLEAN -> KnownClasses.boolean
            ValueKind.STRING -> KnownClasses.string
            else -> error("$kind is not a primitive value")
        }
}
