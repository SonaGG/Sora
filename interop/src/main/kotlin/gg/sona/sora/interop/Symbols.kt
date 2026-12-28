package gg.sona.sora.interop

import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference

internal object Symbols {
    fun code(kind: SymbolKind, signature: Int): Long = SymbolReference.of(kind, signature).code.toLong() and 0xFFFFFFFFL
}
