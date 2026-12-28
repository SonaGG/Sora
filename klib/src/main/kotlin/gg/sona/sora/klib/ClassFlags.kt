package gg.sona.sora.klib

@JvmInline
value class ClassFlags(val bits: Int) {
    val visibility: Visibility get() = FlagBits.visibility(bits)

    val modality: Modality get() = FlagBits.modality(bits)

    val kind: ClassKind get() = FlagBits.select(ClassKind.entries, bits ushr 6 and 7)

    val isInner: Boolean get() = FlagBits.isSet(bits, 9)

    val isData: Boolean get() = FlagBits.isSet(bits, 10)

    val isExternal: Boolean get() = FlagBits.isSet(bits, 11)

    val isExpect: Boolean get() = FlagBits.isSet(bits, 12)

    val isValue: Boolean get() = FlagBits.isSet(bits, 13)

    val isFunctional: Boolean get() = FlagBits.isSet(bits, 14)

    val hasEnumEntries: Boolean get() = FlagBits.isSet(bits, 15)
}
