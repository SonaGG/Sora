package gg.sona.sora.mir

enum class MemoryFlag {
    VOLATILE,
    INVARIANT,
    NON_NULL,
    ACQUIRE,
    ;

    val mask: Int get() = 1 shl ordinal

    companion object {
        const val ALIAS_SHIFT = 4
        const val ALIAS_LIMIT = 1 shl 12
    }
}
