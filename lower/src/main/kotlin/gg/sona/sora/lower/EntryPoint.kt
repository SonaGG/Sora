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

    fun eagerSources(): List<SourceFile> = libraries.flatMap { library ->
        sources(library).filter { source -> declarations(source).any { it.kind == NodeKind.PROPERTY && isEager(it) } }
    }

    private fun takesArguments(function: Declaration): Boolean =
        function.parameters.size == 1 && types.className(function.scope, function.tree[function.parameters.single(), Slot.TYPE]) == ARRAY

    private fun functions(library: Library): Sequence<Declaration> =
        sources(library).flatMap(::declarations).filter { it.kind == NodeKind.FUNCTION }

    private fun sources(library: Library): Sequence<SourceFile> {
        val component = library.ir ?: return emptySequence()
        return (0..<component.fileCount).asSequence().map { library.source(component.file(it)) }
    }

    private fun declarations(source: SourceFile): Sequence<Declaration> =
        (0..<source.file.declarationCount).asSequence().map(source::declaration)

    companion object {
        private const val ARRAY = "kotlin/Array"
        private const val TEST_INITIALIZER = "kotlin.native.internal.test/TestInitializer"
        private const val EAGER = "kotlin.native/EagerInitialization"

        fun isEager(property: Declaration): Boolean = Annotations.has(property, EAGER)
    }
}
