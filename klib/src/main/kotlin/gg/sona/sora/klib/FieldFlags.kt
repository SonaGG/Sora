package gg.sona.sora.klib

@JvmInline
value class FieldFlags(val bits: Int) {
    val visibility: Visibility get() = FlagBits.visibility(bits)

    val isFinal: Boolean get() = FlagBits.isSet(bits, 4)

    val isExternal: Boolean get() = FlagBits.isSet(bits, 5)

    val isStatic: Boolean get() = FlagBits.isSet(bits, 6)
}
