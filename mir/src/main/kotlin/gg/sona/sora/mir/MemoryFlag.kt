package gg.sona.sora.mir

enum class MemoryFlag {
    VOLATILE,
    INVARIANT,
    NON_NULL,
    ;

    val mask: Int get() = 1 shl ordinal
}
