package gg.sona.sora.lower

import gg.sona.sora.klib.SymbolReference

internal class SymbolCache(signatureCount: Int) {
    private val declarations = arrayOfNulls<Declaration>(signatureCount)

    operator fun get(symbol: SymbolReference): Declaration? = declarations.getOrNull(symbol.signature)

    operator fun set(symbol: SymbolReference, declaration: Declaration) {
        if (symbol.signature < declarations.size) declarations[symbol.signature] = declaration
    }
}
