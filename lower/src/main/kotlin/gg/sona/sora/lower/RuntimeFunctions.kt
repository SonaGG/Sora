package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag

internal object RuntimeFunctions {
    private const val MATHEMATICS = "Kotlin_math_"
    private val LEAF = FunctionFlag.NO_SAFEPOINT.mask
    private val PURE = LEAF or FunctionFlag.PURE.mask

    private val pure = setOf(
        "Kotlin_Char_isHighSurrogate", "Kotlin_Char_isLowSurrogate", "Kotlin_Char_isISOControl",
        "Kotlin_Double_isInfinite", "Kotlin_Float_isInfinite",
        "Kotlin_Int_countOneBits", "Kotlin_Int_countLeadingZeroBits", "Kotlin_Int_countTrailingZeroBits",
        "Kotlin_Long_countOneBits", "Kotlin_Long_countLeadingZeroBits", "Kotlin_Long_countTrailingZeroBits",
        "Kotlin_Interop_Vector4f_of", "Kotlin_Interop_Vector4i32_of",
    )
    private val leaves = setOf(
        "Kotlin_String_equals", "Kotlin_String_hashCode", "Kotlin_String_compareTo", "Kotlin_String_indexOfChar",
        "Kotlin_String_lastIndexOfChar", "Kotlin_String_indexOfString", "Kotlin_String_unsafeRangeEquals",
    )

    fun flags(name: String): Int = when {
        name.startsWith(MATHEMATICS) || name in pure -> PURE
        name in leaves || name in NativeBodies.leaves -> LEAF
        else -> 0
    }
}
