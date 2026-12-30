package gg.sona.sora.mir

enum class MemoryFlag {
    VOLATILE,
    INVARIANT,
    NON_NULL,
    ACQUIRE,
    RELAXED,
    ;

    val mask: Int get() = 1 shl ordinal

    companion object {
        val UNDIVIDED = ACQUIRE.mask or RELAXED.mask
        const val ALIAS_SHIFT = 5
        const val ALIAS_LIMIT = 1 shl 11
    }
}
