package gg.sona.sora.klib

@JvmInline
value class PropertyFlags(val bits: Int) {
    val visibility: Visibility get() = FlagBits.visibility(bits)

    val modality: Modality get() = FlagBits.modality(bits)

    val isFakeOverride: Boolean get() = bits ushr 6 and 3 == 1

    val isVar: Boolean get() = FlagBits.isSet(bits, 8)

    val isConst: Boolean get() = FlagBits.isSet(bits, 11)

    val isLateinit: Boolean get() = FlagBits.isSet(bits, 12)

    val isExternal: Boolean get() = FlagBits.isSet(bits, 14)

    val isDelegated: Boolean get() = FlagBits.isSet(bits, 15)

    val isExpect: Boolean get() = FlagBits.isSet(bits, 16)
}
