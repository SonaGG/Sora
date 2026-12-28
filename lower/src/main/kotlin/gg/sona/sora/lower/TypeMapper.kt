package gg.sona.sora.lower

import gg.sona.sora.klib.FunctionInterfaceBuilder
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference

internal class TypeMapper(private val resolver: Resolver) {
    private val primitives = ValueKind.entries.filter { it.className != null }.associate { "kotlin/${it.className}" to Representation(it) }

    fun representation(source: SourceFile, type: Int): Representation = when (type) {
        FunctionInterfaceBuilder.ANY_TYPE -> Representation.REFERENCE
        else -> source.representations[type] ?: compute(source, type).also { source.representations[type] = it }
    }

    fun ofReturn(function: Declaration): Representation = representation(function.source, function[Slot.TYPE])

    fun ofParameter(function: Declaration, parameter: Int): Representation = stored(function.source, function.tree[parameter, Slot.TYPE])

    fun ofParameters(function: Declaration): List<Representation> = function.parameters.map { ofParameter(function, it) }

    fun ofField(field: Declaration): Representation = stored(field.source, field[Slot.TYPE])

    fun className(source: SourceFile, type: Int): String? = classSymbol(source, type)?.let(source::name)

    fun isUnboxed(type: Declaration): Boolean = type.classFlags.isValue || type.name in NATIVE_POINTERS

    fun ofValueClass(type: Declaration, isNullable: Boolean = false): Representation {
        if (type.name in NATIVE_POINTERS) {
            return if (isNullable && type.name == NATIVE_POINTER) Representation.REFERENCE else Representation(ValueKind.POINTER, type, isNullable)
        }
        val (source, underlying) = underlyingType(type)
        val kind = stored(source, underlying).kind
        if (!isNullable) return Representation(kind, type)
        val hasSpareNull = (kind == ValueKind.REFERENCE || kind == ValueKind.POINTER) && !acceptsNull(source, underlying)
        return if (hasSpareNull) Representation(kind, type, isNullable = true) else Representation.REFERENCE
    }

    fun erased(scope: Scope, type: Int): ErasedType {
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return ErasedType(null, acceptsNull = false)
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        val isNullable = tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        if (symbol.kind != SymbolKind.CLASS) return ErasedType(null, acceptsNull = true)
        return ErasedType(resolver.resolve(scope, symbol), isNullable)
    }

    fun stored(source: SourceFile, type: Int): Representation =
        representation(source, type).takeIf(Representation::isValue) ?: Representation.REFERENCE

    private fun underlyingType(type: Declaration): Pair<SourceFile, Int> {
        val declared = type[Slot.UNDERLYING_TYPE]
        if (declared != IrTree.NONE) return type.source to declared
        val field = type.fields.single()
        return field.source to field[Slot.TYPE]
    }

    private fun acceptsNull(source: SourceFile, type: Int): Boolean {
        val tree = IrTree(64)
        val node = source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) == NodeKind.DEFINITELY_NOT_NULL_TYPE) return false
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return true
        val isClass = SymbolReference(tree[node, Slot.SYMBOL]).kind == SymbolKind.CLASS
        return !isClass || tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal || representation(source, type).isNullable
    }

    private fun classSymbol(source: SourceFile, type: Int): SymbolReference? {
        if (type == FunctionInterfaceBuilder.ANY_TYPE) return null
        val tree = IrTree(64)
        val node = source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return null
        return SymbolReference(tree[node, Slot.SYMBOL]).takeIf { it.kind == SymbolKind.CLASS }
    }

    private fun compute(source: SourceFile, type: Int): Representation {
        val tree = IrTree(64)
        val node = source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return Representation.REFERENCE
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind != SymbolKind.CLASS) return Representation.REFERENCE
        val isNullable = tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        val name = source.name(symbol)
        val primitive = primitives[name]
        if (primitive != null) return if (isNullable) Representation.REFERENCE else primitive
        if (name == VECTOR) throw UnsupportedFeatureException("Vector128")
        if (name.startsWith(SignatureName.LOCAL_PREFIX) || FunctionInterfaces.isInterface(name)) return Representation.REFERENCE
        val declaration = resolver.find(Scope(source), symbol) ?: return Representation.REFERENCE
        return if (isUnboxed(declaration)) ofValueClass(declaration, isNullable) else Representation.REFERENCE
    }

    private companion object {
        const val NATIVE_POINTER = "kotlin.native.internal/NativePtr"
        const val VECTOR = "kotlinx.cinterop/Vector128"
        val NATIVE_POINTERS = setOf(NATIVE_POINTER, "kotlin.native.internal/NonNullNativePtr")
    }
}
