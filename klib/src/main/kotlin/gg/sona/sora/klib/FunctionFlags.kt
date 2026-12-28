package gg.sona.sora.klib

@JvmInline
value class FunctionFlags(val bits: Int) {
    val visibility: Visibility get() = FlagBits.visibility(bits)

    val modality: Modality get() = FlagBits.modality(bits)

    val isFakeOverride: Boolean get() = bits ushr 6 and 3 == 1

    val isOperator: Boolean get() = FlagBits.isSet(bits, 8)

    val isInfix: Boolean get() = FlagBits.isSet(bits, 9)

    val isInline: Boolean get() = FlagBits.isSet(bits, 10)

    val isTailrec: Boolean get() = FlagBits.isSet(bits, 11)

    val isExternal: Boolean get() = FlagBits.isSet(bits, 12)

    val isSuspend: Boolean get() = FlagBits.isSet(bits, 13)

    val isExpect: Boolean get() = FlagBits.isSet(bits, 14)

    val isPrimary: Boolean get() = FlagBits.isSet(bits, 15)
}
