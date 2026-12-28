package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind

internal class EntryPoint(private val libraries: List<Library>) {
    fun find(name: String): Declaration {
        val candidates = libraries.asSequence().flatMap(::functions).filter { it.name == name }.toList()
        return candidates.firstOrNull { it.parameters.isEmpty() }
            ?: throw if (candidates.isEmpty()) UnresolvedSymbolException(name) else UnsupportedFeatureException("Entry point with arguments")
    }

    private fun functions(library: Library): Sequence<Declaration> {
        val component = library.ir ?: return emptySequence()
        return (0..<component.fileCount).asSequence().map { library.source(component.file(it)) }.flatMap { source ->
            (0..<source.file.declarationCount).asSequence().map(source::declaration).filter { it.kind == NodeKind.FUNCTION }
        }
    }
}
