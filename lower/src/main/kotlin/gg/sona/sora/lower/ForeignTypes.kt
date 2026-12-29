package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind

internal object ForeignTypes {
    const val POINTED = "kotlinx.cinterop/NativePointed"
    const val POINTER = "kotlinx.cinterop/CPointer"
    const val VECTOR = "kotlinx.cinterop/Vector128"
    private const val CALL = "kotlinx.cinterop.internal/CCall"
    const val PACKAGE = "kotlinx.cinterop/"
    private const val SYMBOL_NAME = "kotlin.native/SymbolName"
    private const val STRUCT_LAYOUT = "kotlinx.cinterop.internal/CStruct.VarType"
    private const val ENUM_LAYOUT = "kotlinx.cinterop.internal/CEnumVarTypeSize"
    private val SIZES = mapOf(
        "BooleanVarOf" to 1L, "ByteVarOf" to 1L, "UByteVarOf" to 1L, "ShortVarOf" to 2L, "UShortVarOf" to 2L, "IntVarOf" to 4L,
        "UIntVarOf" to 4L, "LongVarOf" to 8L, "ULongVarOf" to 8L, "FloatVarOf" to 4L, "DoubleVarOf" to 8L, "CPointerVarOf" to 8L,
    )

    fun isForeign(function: Declaration, resolver: Resolver): Boolean =
        function.kind == NodeKind.FUNCTION && (symbolOf(function) != null || ForeignMember.of(function, resolver) != null || ObjectiveMessage.of(function) != null)

    fun symbolOf(function: Declaration): String? =
        Annotations.argument(function, CALL) ?: if (function.function.isExternal) Annotations.argument(function, SYMBOL_NAME) else null

    fun layout(type: Declaration): ForeignLayout? {
        SIZES[type.name.removePrefix(PACKAGE)]?.let { return ForeignLayout(it, it) }
        val companion = type.companion ?: return null
        Annotations.numbers(companion, STRUCT_LAYOUT)?.let { [size, alignment] -> return ForeignLayout(size, alignment) }
        return Annotations.numbers(companion, ENUM_LAYOUT)?.let { [size] -> ForeignLayout(size, size) }
    }
}
