package gg.sona.sora.klib

@JvmInline
value class VariableFlags(val bits: Int) {
    val isVar: Boolean get() = FlagBits.isSet(bits, 1)

    val isConst: Boolean get() = FlagBits.isSet(bits, 2)

    val isLateinit: Boolean get() = FlagBits.isSet(bits, 3)
}
