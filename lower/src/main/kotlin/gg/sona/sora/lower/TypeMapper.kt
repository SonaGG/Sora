package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference

internal class TypeMapper(private val resolver: Resolver) {
    private val tree = IrTree(256)
    private val decoder = IrDecoder(tree)
    private val primitives = Representation.entries.filter { it.className != null }.associateBy { "kotlin/${it.className}" }

    fun representation(source: SourceFile, type: Int): Representation =
        source.representations[type] ?: compute(source, type).also { source.representations[type] = it }

    fun ofReturn(function: Declaration): Representation = representation(function.source, function[Slot.TYPE])

    fun ofParameters(function: Declaration): List<Representation> =
        function.parameters.map {
            representation(function.source, function.tree[it, Slot.TYPE]).takeIf(Representation::isValue) ?: Representation.REFERENCE
        }

    fun ofField(field: Declaration): Representation =
        representation(field.source, field[Slot.TYPE]).takeIf(Representation::isValue) ?: Representation.REFERENCE

    fun className(source: SourceFile, type: Int): String? {
        tree.clear()
        val node = source.file.type(type, decoder)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return null
        return SymbolReference(tree[node, Slot.SYMBOL]).takeIf { it.kind == SymbolKind.CLASS }?.let(source::name)
    }

    fun erased(source: SourceFile, type: Int): ErasedType {
        tree.clear()
        val node = source.file.type(type, decoder)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return ErasedType(null, acceptsNull = false)
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        val isNullable = tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        if (symbol.kind != SymbolKind.CLASS) return ErasedType(null, acceptsNull = true)
        return ErasedType(resolver.resolve(source, symbol), isNullable)
    }

    private fun compute(source: SourceFile, type: Int): Representation {
        tree.clear()
        val node = source.file.type(type, decoder)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return Representation.REFERENCE
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind != SymbolKind.CLASS) return Representation.REFERENCE
        val isNullable = tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        val name = source.name(symbol)
        val primitive = primitives[name]
        if (primitive != null) return if (isNullable) Representation.REFERENCE else primitive
        if (name in NATIVE_POINTERS || resolver.resolve(source, symbol).classFlags.isValue) throw UnsupportedFeatureException("Value class $name")
        return Representation.REFERENCE
    }

    private companion object {
        val NATIVE_POINTERS = setOf("kotlin.native.internal/NativePtr", "kotlin.native.internal/NonNullNativePtr")
    }
}
