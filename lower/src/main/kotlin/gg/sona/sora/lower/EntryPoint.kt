package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class EntryPoint(private val libraries: List<Library>, private val types: TypeMapper) {
    fun find(name: String): Declaration {
        val candidates = libraries.asSequence().flatMap(::functions).filter { it.name == name }.toList()
        val accepted = candidates.firstOrNull(::takesArguments) ?: candidates.firstOrNull { it.parameters.isEmpty() }
        if (accepted != null && !accepted.isSuspend) return accepted
        throw when {
            candidates.isEmpty() -> UnresolvedSymbolException(name)
            accepted == null -> UnsupportedFeatureException("Entry point $name must take no parameters or an Array<String>")
            else -> UnsupportedFeatureException("Entry point $name can not be a suspending function")
        }
    }

    fun testInitializers(libraries: List<Library>): List<Declaration> =
        libraries.flatMap { library -> functions(library).filter { Annotations.has(it, TEST_INITIALIZER) } }

    private fun takesArguments(function: Declaration): Boolean =
        function.parameters.size == 1 && types.className(function.scope, function.tree[function.parameters.single(), Slot.TYPE]) == ARRAY

    private fun functions(library: Library): Sequence<Declaration> {
        val component = library.ir ?: return emptySequence()
        return (0..<component.fileCount).asSequence().map { library.source(component.file(it)) }.flatMap { source ->
            (0..<source.file.declarationCount).asSequence().map(source::declaration).filter { it.kind == NodeKind.FUNCTION }
        }
    }

    private companion object {
        const val ARRAY = "kotlin/Array"
        const val TEST_INITIALIZER = "kotlin.native.internal.test/TestInitializer"
    }
}
