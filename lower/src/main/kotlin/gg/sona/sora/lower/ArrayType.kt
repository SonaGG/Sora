package gg.sona.sora.lower

internal enum class ArrayType(val element: Representation, val symbol: String) {
    Array(Representation.REFERENCE, "sora_array_type"),
    BooleanArray(Representation.BOOLEAN, "sora_boolean_array_type"),
    ByteArray(Representation.BYTE, "sora_byte_array_type"),
    CharArray(Representation.CHAR, "sora_char_array_type"),
    ShortArray(Representation.SHORT, "sora_short_array_type"),
    IntArray(Representation.INT, "sora_int_array_type"),
    LongArray(Representation.LONG, "sora_long_array_type"),
    FloatArray(Representation.FLOAT, "sora_float_array_type"),
    DoubleArray(Representation.DOUBLE, "sora_double_array_type"),
    NativePtrArray(Representation.POINTER, "sora_native_ptr_array_type"),
    ;

    val className: String get() = if (this == NativePtrArray) "kotlin.native.internal/$name" else "kotlin/$name"

    val layout: ObjectLayout
        get() = ObjectLayout(className, dataOffset, elementSize = element.size, elementsAreReferences = element.isReference)

    val dataOffset: Int get() = if (element.size == Long.SIZE_BYTES) 16 else 12

    companion object {
        const val LENGTH_OFFSET = ObjectLayout.HEADER_SIZE
        private val byClass = entries.associateBy { it.className }

        private val unsigned = listOf(ByteArray, ShortArray, IntArray, LongArray).associateBy { "kotlin/U${it.name}" }

        fun of(className: String?): ArrayType? = byClass[className]

        fun ofVararg(className: String?): ArrayType? = byClass[className] ?: unsigned[className]
    }
}
