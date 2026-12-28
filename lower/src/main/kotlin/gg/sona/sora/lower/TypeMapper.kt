package gg.sona.sora.lower

import gg.sona.sora.klib.FunctionInterfaceBuilder
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Modality
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeProjection

internal class TypeMapper(private val resolver: Resolver) {
    private val pointed = HashMap<Declaration, Boolean>()
    private val open = HashSet<Declaration>()
    private val recursive = HashSet<Declaration>()
    private val primitives = ValueKind.entries.filter { it.className != null }.associate { "kotlin/${it.className}" to Representation(it) }

    fun representation(scope: Scope, type: Int): Representation {
        if (type == FunctionInterfaceBuilder.ANY_TYPE) return Representation.REFERENCE
        if (type == FunctionInterfaceBuilder.UNIT_TYPE) return Representation.UNIT
        scope.representations?.let { known -> return known[type] ?: compute(scope, type).also { known[type] = it } }
        return scope.source.representations[type] ?: compute(scope, type).also { scope.source.representations[type] = it }
    }

    fun ofReturn(function: Declaration): Representation = representation(function.scope, function[Slot.TYPE])

    fun ofParameter(function: Declaration, parameter: Int): Representation = stored(function.scope, function.tree[parameter, Slot.TYPE])

    fun ofParameters(function: Declaration): List<Representation> = function.parameters.map { ofParameter(function, it) }

    fun ofField(field: Declaration): Representation {
        val representation = stored(field.scope, field[Slot.TYPE])
        return if (representation.isReference || !field.isUncheckedLateinit) representation else Representation.REFERENCE
    }

    fun className(scope: Scope, type: Int): String? {
        if (type < IrTree.NONE) return null
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return null
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind == SymbolKind.CLASS) return scope.source.name(symbol)
        return scope.typeArgument(symbol)?.let { className(it.scope, it.type) }
    }

    fun declaration(scope: Scope, type: Int): Declaration? {
        if (type < IrTree.NONE) return null
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return null
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind == SymbolKind.CLASS) return resolver.resolve(scope, symbol)
        return scope.typeArgument(symbol)?.let { declaration(it.scope, it.type) }
    }

    fun argument(scope: Scope, type: Int, index: Int): Pair<Scope, Int>? {
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return null
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind != SymbolKind.CLASS) return scope.typeArgument(symbol)?.let { argument(it.scope, it.type, index) }
        val projection = TypeProjection(tree.element(tree[node, Slot.TYPE_PROJECTIONS], index))
        return if (projection.isStar) null else scope to projection.type
    }

    fun primitive(scope: Scope, type: Int): Representation? = className(scope, type)?.let(primitives::get)

    fun isUnboxed(type: Declaration): Boolean =
        type.classFlags.isValue && isInline(type) || type.name in NATIVE_POINTERS || type.name == ForeignTypes.POINTER || isPointed(type)

    fun isPointed(type: Declaration): Boolean = pointed.getOrPut(type) {
        type.name == ForeignTypes.POINTED || type.name != ANY && resolver.supertypes(type).any(::isPointed)
    }

    fun ofValueClass(type: Declaration, isNullable: Boolean = false): Representation {
        if (type.name in NATIVE_POINTERS) {
            return if (isNullable && type.name == NATIVE_POINTER) Representation.REFERENCE else Representation(ValueKind.POINTER, type, isNullable)
        }
        if (isPointed(type)) return Representation(ValueKind.POINTER, resolver.classNamed("kotlinx.cinterop", "NativePointed"), isNullable)
        if (!open.add(type)) {
            recursive.add(type)
            return Representation.REFERENCE
        }
        val (scope, underlying) = underlyingType(type)
        val kind = stored(scope, underlying).kind
        open.remove(type)
        if (!isNullable) return Representation(kind, type)
        val hasSpareNull = (kind == ValueKind.REFERENCE || kind == ValueKind.POINTER) && !acceptsNull(scope, underlying)
        return if (hasSpareNull) Representation(kind, type, isNullable = true) else Representation.REFERENCE
    }

    fun erased(scope: Scope, type: Int): ErasedType {
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return ErasedType(null, acceptsNull = false)
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        val isNullable = tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        if (symbol.kind != SymbolKind.CLASS) {
            val argument = scope.typeArgument(symbol)?.takeIf(TypeArgument::isReified) ?: return ErasedType(null, acceptsNull = true)
            val erased = erased(argument.scope, argument.type)
            return ErasedType(erased.declaration, erased.acceptsNull || isNullable)
        }
        return ErasedType(resolver.resolve(scope, symbol), isNullable)
    }

    fun stored(scope: Scope, type: Int): Representation =
        representation(scope, type).takeIf(Representation::isValue) ?: Representation.REFERENCE

    fun comparesByValue(type: Declaration): Boolean {
        if (!type.classFlags.isValue) return true
        val equals = type.functions.firstOrNull { it.simpleName == "equals" && it.parameters.size == 2 && it[Slot.OVERRIDDEN] != IrTree.NONE }
        if (equals != null && GENERATED !in type.source.string(equals[Slot.ORIGIN])) return false
        return underlyingType(type).let { (scope, underlying) -> stored(scope, underlying) }.valueClass?.let(::comparesByValue) != false
    }

    private fun isInline(type: Declaration): Boolean {
        if (type[Slot.UNDERLYING_TYPE] != IrTree.NONE) return true
        return type.classFlags.modality == Modality.FINAL && type.fields.size == 1 && resolver.superclass(type) == null
    }

    private fun underlyingType(type: Declaration): Pair<Scope, Int> {
        val declared = type[Slot.UNDERLYING_TYPE]
        if (declared != IrTree.NONE) return type.scope to declared
        val field = type.fields.single()
        return field.scope to field[Slot.TYPE]
    }

    private fun acceptsNull(scope: Scope, type: Int): Boolean {
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) == NodeKind.DEFINITELY_NOT_NULL_TYPE) return false
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return true
        val isClass = SymbolReference(tree[node, Slot.SYMBOL]).kind == SymbolKind.CLASS
        if (!isClass || tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal) return true
        val valueClass = representation(scope, type).valueClass?.takeIf { it.classFlags.isValue } ?: return false
        return underlyingType(valueClass).let { (inner, underlying) -> acceptsNull(inner, underlying) }
    }

    private fun compute(scope: Scope, type: Int): Representation {
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return Representation.REFERENCE
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        val isNullable = tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        if (symbol.kind != SymbolKind.CLASS) return ofArgument(ofParameter(scope, symbol), isNullable)
        val name = scope.source.name(symbol)
        val primitive = primitives[name]
        if (primitive != null) return if (isNullable) Representation.REFERENCE else primitive
        if (name == VECTOR) throw UnsupportedFeatureException("Vector128")
        if (name.startsWith(SignatureName.LOCAL_PREFIX) || FunctionInterfaces.isInterface(name)) return Representation.REFERENCE
        val declaration = resolver.declared(scope, symbol) ?: return Representation.REFERENCE
        return if (isUnboxed(declaration)) ofValueClass(declaration, isNullable) else Representation.REFERENCE
    }

    private fun ofParameter(scope: Scope, parameter: SymbolReference): Representation? {
        scope.typeArgument(parameter)?.let { return representation(it.scope, it.type) }
        val bound = scope.source.bound(parameter) ?: return null
        return representation(scope, bound).takeUnless { it.valueClass in recursive }
    }

    private fun ofArgument(representation: Representation?, isNullable: Boolean): Representation {
        return when {
            representation == null -> Representation.REFERENCE
            representation == Representation.NOTHING -> Representation.REFERENCE
            !isNullable || representation == Representation.REFERENCE -> representation
            representation.valueClass != null -> ofValueClass(representation.valueClass, isNullable = true)
            else -> Representation.REFERENCE
        }
    }

    private companion object {
        const val ANY = "kotlin/Any"
        const val GENERATED = "GENERATED_"
        const val NATIVE_POINTER = "kotlin.native.internal/NativePtr"
        const val VECTOR = "kotlinx.cinterop/Vector128"
        val NATIVE_POINTERS = setOf(NATIVE_POINTER, "kotlin.native.internal/NonNullNativePtr")
    }
}
