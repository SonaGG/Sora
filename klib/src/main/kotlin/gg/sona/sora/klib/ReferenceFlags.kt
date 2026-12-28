package gg.sona.sora.klib

@JvmInline
value class ReferenceFlags(val bits: Int) {
    val hasUnitConversion: Boolean get() = FlagBits.isSet(bits, 0)

    val hasSuspendConversion: Boolean get() = FlagBits.isSet(bits, 1)

    val hasVarargConversion: Boolean get() = FlagBits.isSet(bits, 2)

    val isRestrictedSuspension: Boolean get() = FlagBits.isSet(bits, 3)
}
