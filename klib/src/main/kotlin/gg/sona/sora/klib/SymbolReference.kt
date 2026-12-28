package gg.sona.sora.klib

@JvmInline
value class SymbolReference(val code: Int) {
    val signature: Int get() = code ushr KIND_BITS

    val kind: SymbolKind get() = SymbolKind.entries[code and KIND_MASK]

    internal companion object {
        const val KIND_BITS = 8
        const val KIND_MASK = 0xFF
        const val MAX_SIGNATURE = 0xFFFFFFL
        val KIND_COUNT = SymbolKind.entries.size
    }
}
