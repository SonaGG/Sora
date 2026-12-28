package gg.sona.sora.klib

@JvmInline
value class SignatureFlags(val bits: Int) {
    val isExpect: Boolean get() = FlagBits.isSet(bits, 0)

    val isJavaForKotlinOverrideProperty: Boolean get() = FlagBits.isSet(bits, 1)

    val isNativeInteropLibrary: Boolean get() = FlagBits.isSet(bits, 2)

    val isSyntheticJavaProperty: Boolean get() = FlagBits.isSet(bits, 3)
}
