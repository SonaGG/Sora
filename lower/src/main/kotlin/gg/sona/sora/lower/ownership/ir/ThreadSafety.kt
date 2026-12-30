package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.Modality
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.PropertyFlags
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeProjection
import gg.sona.sora.lower.Annotations
import gg.sona.sora.lower.ArrayType
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.FunctionInterfaces
import gg.sona.sora.lower.Scope
import gg.sona.sora.lower.ownership.Ownership
import gg.sona.sora.lower.ownership.ValueType

internal class ThreadSafety(private val types: TypeFacts) {
    private val known = HashMap<Pair<Declaration, String>, String?>()
    private val origins = FieldOrigins()
    private val parameters = HashMap<Pair<Any, Int>, Pair<Declaration, Int>>()

    fun declare(owner: Declaration) {
        for (parameter in owner.typeParameters) parameters[owner.source to owner.tree[parameter, Slot.SYMBOL]] = owner to parameter
    }

    fun obstacle(scope: Scope, type: Int, annotation: String): String? {
        if (type < 0) return "it can be any value"
        val (tree, node) = scope.source.type(type)
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return "its type is not known"
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        if (symbol.kind != SymbolKind.CLASS) {
            scope.typeArgument(symbol)?.let { return obstacle(it.scope, it.type, annotation) }
            val (owner, parameter) = parameters[scope.source to symbol.code] ?: return "its type is not known"
            if (Annotations.has(owner, parameter, annotation)) return null
            return "`${owner.source.string(owner.tree[parameter, Slot.NAME])}` can be any type"
        }
        val name = scope.source.name(symbol)
        if (name in PLAIN) return null
        if (FunctionInterfaces.isInterface(name)) return "a function value can hold anything"
        val declaration = types.resolve(scope, symbol) ?: return "$name is not known"
        if (!isContainer(name, annotation)) ofClass(declaration, annotation)?.let { return it }
        types.projections(scope, type).forEachIndexed { index, code ->
            val projection = TypeProjection(code)
            if (projection.isStar) return "its type arguments are not known"
            for (needed in needs(declaration, index, annotation)) obstacle(scope, projection.type, needed)?.let { return it }
        }
        return null
    }

    fun isReadableArray(scope: Scope, type: Int): Boolean {
        val name = types.classOf(scope, type)?.name ?: return false
        return ArrayType.of(name) != null && obstacle(scope, type, OwnershipNames.SEND) == null
    }

    fun ofClass(type: Declaration, annotation: String): String? {
        val key = type to annotation
        if (key in known) return known[key]
        known[key] = null
        return find(type, annotation).also { known[key] = it }
    }

    private fun needs(type: Declaration, index: Int, annotation: String): List<String> {
        val parameter = type.typeParameters.getOrNull(index) ?: return listOf(annotation)
        val isKept = annotation == OwnershipNames.SEND && types.ownership(type) == Ownership.NONE
        return MARKS.filter { Annotations.has(type, parameter, it) }.ifEmpty { listOf(if (isKept) OwnershipNames.SYNC else annotation) }
    }

    private fun isContainer(name: String, annotation: String): Boolean = when (annotation) {
        OwnershipNames.SEND -> name in CONTAINERS || name in READABLE || ArrayType.of(name) != null
        READING -> name in READABLE
        else -> false
    }

    private fun find(type: Declaration, annotation: String): String? {
        val name = type.name.substringBefore('#')
        if (isPlain(name) || Annotations.has(type, if (annotation == READING) OwnershipNames.SYNC else annotation)) return null
        if (name == SHARED_VARIABLE) return ValueType.CHANGING
        if (ArrayType.of(name) != null) return "the elements of ${name.replace('/', '.')} can change"
        if (name == POINTER) return "a pointer can lead to anything"
        if (type.isSynthetic) return "a function value can hold anything"
        val isOwned = types.ownership(type) != Ownership.NONE
        val flags = type.classFlags
        when {
            flags.kind == ClassKind.INTERFACE && flags.modality != Modality.SEALED -> return "$name is an interface, and its implementations can change"
            flags.modality == Modality.SEALED -> for (subclass in subclasses(type)) ofClass(subclass, annotation)?.let { return it }
            flags.modality != Modality.FINAL && flags.kind != ClassKind.ENUM_CLASS -> return "$name is open, and its subclasses can change"
        }
        return fields(type, annotation, isOwned)
    }

    private fun fields(type: Declaration, annotation: String, isOwned: Boolean): String? {
        val isSent = annotation == OwnershipNames.SEND
        for (field in type.fields) {
            val name = field.parent?.simpleName ?: field.simpleName
            val isVariable = field.parent?.kind == NodeKind.PROPERTY && PropertyFlags(field.parent[Slot.FLAGS]).isVar
            val owner = type.name.substringAfterLast('/').substringBefore('#')
            if (isVariable && !isOwned && !isSent) return "the property `$name` of $owner can change"
            if (isOwnParameter(type, field)) continue
            val isReplaced = isSent && isVariable && !isOwnedType(field)
            val isGiven = isSent && !isReplaced && !isOwnedType(field) && origins.isGiven(type, field)
            if (isGiven && obstacle(field.scope, field[Slot.TYPE], OwnershipNames.SYNC) != null) return "the property `$name` of $owner was passed in and can still be used elsewhere"
            obstacle(field.scope, field[Slot.TYPE], if (isReplaced) OwnershipNames.SYNC else annotation)?.let { return "$it (property `$name` of $owner)" }
        }
        return types.resolver.superclass(type)?.let { fields(it, annotation, isOwned) }
    }

    private fun isOwnedType(field: Declaration): Boolean = types.classOf(field.scope, field[Slot.TYPE])?.let(types::ownership) == Ownership.OWNED

    private fun isOwnParameter(type: Declaration, field: Declaration): Boolean {
        val (tree, node) = field.source.type(field[Slot.TYPE])
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return false
        return type.typeParameters.any { type.tree[it, Slot.SYMBOL] == tree[node, Slot.SYMBOL] }
    }

    private fun subclasses(type: Declaration): List<Declaration> {
        val block = type[Slot.SEALED_SUBCLASSES]
        return List(type.tree.count(block)) { types.resolver.resolve(type.scope, SymbolReference(type.tree.element(block, it))) }
    }

    private fun isPlain(name: String): Boolean = name in PLAIN || ATOMICS.any(name::startsWith)

    companion object {
        const val READING = "reading"
        private const val POINTER = "kotlin.native.internal/NativePtr"
        private const val SHARED_VARIABLE = "kotlin.internal/SharedVariableBox"
        private val MARKS = listOf(OwnershipNames.SEND, OwnershipNames.SYNC)
        private val ATOMICS = listOf("kotlin.concurrent.atomics/Atomic", "kotlin.concurrent/Atomic")
        private val READABLE = listOf("Iterable", "Collection", "List", "Set", "Map").mapTo(HashSet()) { "kotlin.collections/$it" }
        private val CONTAINERS = listOf(
            "MutableIterable", "MutableCollection", "MutableList", "MutableSet", "MutableMap", "ArrayList", "ArrayDeque", "HashMap", "HashSet", "LinkedHashMap", "LinkedHashSet",
        ).mapTo(HashSet()) { "kotlin.collections/$it" } + setOf("kotlin.text/StringBuilder", "gg.sona.sora/FlatArray", "gg.sona.sora/FlatList")
        private val PLAIN = setOf(
            "kotlin/Boolean", "kotlin/Byte", "kotlin/Short", "kotlin/Int", "kotlin/Long", "kotlin/Char", "kotlin/Float", "kotlin/Double",
            "kotlin/UByte", "kotlin/UShort", "kotlin/UInt", "kotlin/ULong", "kotlin/String", "kotlin/Unit", "kotlin/Nothing", "kotlin.reflect/KClass",
            "kotlin.ranges/IntRange", "kotlin.ranges/LongRange", "kotlin.ranges/CharRange",
        )
    }
}
