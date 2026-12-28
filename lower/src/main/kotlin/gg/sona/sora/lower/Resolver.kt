package gg.sona.sora.lower

import gg.sona.sora.klib.Fingerprint
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.SignatureHasher
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

class Resolver(private val libraries: List<Library>) {
    private val hasher = SignatureHasher()

    fun resolve(source: SourceFile, symbol: SymbolReference): Declaration {
        hasher.hash(source.file, symbol.signature)
        val signature = hasher.fingerprint()
        val candidates = if (hasher.isPublic) libraries else listOf(source.library)
        candidates.firstNotNullOfOrNull { it.declarations[signature] }?.let { return it }
        if (hasher.hashTopLevel(source.file, symbol.signature)) find(candidates, hasher.fingerprint(), signature)?.let { return it }
        throw UnresolvedSymbolException(source.name(symbol))
    }

    fun implementation(function: Declaration): Declaration? = when {
        !function.function.isFakeOverride -> function.takeUnless { it.isAbstract }
        else -> overridden(function).firstNotNullOfOrNull(::implementation)
    }

    fun overrides(function: Declaration, base: Declaration): Boolean =
        function === base || overridden(function).any { overrides(it, base) }

    private fun overridden(function: Declaration): List<Declaration> {
        val block = function[Slot.OVERRIDDEN]
        if (block == IrTree.NONE) return emptyList()
        return List(function.tree.count(block)) { resolve(function.source, SymbolReference(function.tree.element(block, it))) }
    }

    private fun find(libraries: List<Library>, topLevel: Fingerprint, signature: Fingerprint): Declaration? {
        for (library in libraries) {
            if (library.load(topLevel)) library.declarations[signature]?.let { return it }
        }
        return null
    }
}
