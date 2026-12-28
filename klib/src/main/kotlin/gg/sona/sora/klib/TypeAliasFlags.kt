package gg.sona.sora.klib

@JvmInline
value class TypeAliasFlags(val bits: Int) {
    val visibility: Visibility get() = FlagBits.visibility(bits)

    val isActual: Boolean get() = FlagBits.isSet(bits, 4)
}
