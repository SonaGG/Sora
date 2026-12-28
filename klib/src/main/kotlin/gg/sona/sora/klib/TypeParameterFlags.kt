package gg.sona.sora.klib

@JvmInline
value class TypeParameterFlags(val bits: Int) {
    val variance: Variance get() = FlagBits.select(Variance.entries, bits ushr 1 and 3)

    val isReified: Boolean get() = FlagBits.isSet(bits, 3)
}
