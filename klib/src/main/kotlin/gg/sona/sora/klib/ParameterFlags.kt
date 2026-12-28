package gg.sona.sora.klib

@JvmInline
value class ParameterFlags(val bits: Int) {
    val isCrossinline: Boolean get() = FlagBits.isSet(bits, 2)

    val isNoinline: Boolean get() = FlagBits.isSet(bits, 3)

    val isHidden: Boolean get() = FlagBits.isSet(bits, 4)

    val isAssignable: Boolean get() = FlagBits.isSet(bits, 5)
}
