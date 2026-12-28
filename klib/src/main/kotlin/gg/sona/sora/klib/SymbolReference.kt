package gg.sona.sora.klib

@JvmInline
value class SymbolReference(val code: Int) {
    val signature: Int get() = code ushr KIND_BITS

    val kind: SymbolKind get() = SymbolKind.entries[code and KIND_MASK]

    companion object {
        internal const val KIND_BITS = 8
        internal const val KIND_MASK = 0xFF
        internal const val MAX_SIGNATURE = 0xFFFFFFL
        internal val KIND_COUNT = SymbolKind.entries.size

        fun of(kind: SymbolKind, signature: Int): SymbolReference = SymbolReference(signature shl KIND_BITS or kind.ordinal)
    }
}
