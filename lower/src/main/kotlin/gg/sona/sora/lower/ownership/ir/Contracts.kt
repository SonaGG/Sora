package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.Annotations
import gg.sona.sora.lower.ArrayType
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.TraceName
import gg.sona.sora.lower.ownership.Contract
import gg.sona.sora.lower.ownership.Demand
import gg.sona.sora.lower.ownership.LambdaUse
import gg.sona.sora.lower.ownership.Mode
import gg.sona.sora.lower.ownership.Ownership

internal class Contracts(private val types: TypeFacts) {
    private val known = HashMap<Declaration, Contract>()

    fun of(function: Declaration): Contract = known.getOrPut(function) { create(function) }

    fun has(function: Declaration, annotation: String): Boolean =
        Annotations.has(function, annotation) || function.parent?.kind == NodeKind.PROPERTY && Annotations.has(function.parent, annotation)

    fun isTrusted(function: Declaration): Boolean =
        has(function, OwnershipNames.TRUSTED) || generateSequence(function.owner, Declaration::owner).any { Annotations.has(it, OwnershipNames.TRUSTED) }

    fun isExpanded(function: Declaration): Boolean = function.kind == NodeKind.FUNCTION && function.function.isInline &&
        !has(function, OwnershipNames.TRUSTED) && function.parameters.any { types.isFunction(function.scope, function.tree[it, Slot.TYPE]) }

    fun isClosing(function: Declaration): Boolean {
        if (function.name == CLOSE_FINALLY) return true
        if (function.kind != NodeKind.FUNCTION || function.simpleName != "close" || function.regularParameterCount != 0) return false
        val owner = function.owner ?: return false
        return types.ownership(owner) == Ownership.OWNED || isCloseable(owner)
    }

    fun closing(type: Declaration): Declaration? = if (type.isSynthetic) null else types.resolver.ancestors(type).firstNotNullOfOrNull { ancestor ->
        ancestor.functions.firstOrNull { isClosing(it) && !it.isSuspend && (it.isAbstract || it[Slot.BODY] != IrTree.NONE) }
    }

    fun isCloseable(type: Declaration): Boolean = !type.isSynthetic && types.resolver.ancestors(type).any { it.name == CLOSEABLE }

    private fun create(function: Declaration): Contract {
        val isClosing = isClosing(function)
        val receiver = when {
            isClosing || has(function, OwnershipNames.CONSUMES) -> Mode.OWNED
            isWriting(function) -> Mode.EXCLUSIVE
            else -> Mode.SHARED
        }
        val declared = types.of(function.scope, function[Slot.TYPE])
        return Contract(
            name = TraceName.of(function),
            demands = function.parameters.map { demand(function, it, receiver) },
            result = result(function, declared.ownership),
            isSuspending = function.isSuspend,
            isClosing = isClosing,
            neverReturns = types.isNothing(function.scope, function[Slot.TYPE]),
            isHarmless = function.owner?.name == "kotlin/Any",
            isGuard = has(function, OwnershipNames.GUARD),
            isReading = isReading(function),
            isCopying = function.name in COPIES,
            isGeneric = types.isParameter(function.scope, function[Slot.TYPE]),
        )
    }

    private fun isReading(function: Declaration): Boolean {
        val member = function.parent?.takeIf { it.kind == NodeKind.PROPERTY } ?: function
        if (member.name in COPIES) return true
        val isKnown = isArray(function.owner) || function.owner == null && member.name == "$COLLECTIONS/${member.simpleName}"
        return isKnown && member.simpleName in READS
    }

    private fun isWriting(function: Declaration): Boolean {
        if (has(function, OwnershipNames.EXCLUSIVE)) return true
        return function.parent?.kind == NodeKind.PROPERTY && function.node == function.parent[Slot.SETTER_FUNCTION]
    }

    private fun demand(function: Declaration, parameter: Int, receiver: Mode): Demand {
        val type = function.tree[parameter, Slot.TYPE]
        val ownership = types.classOf(function.scope, type)?.let(types::ownership) ?: Ownership.NONE
        val isFunction = types.isFunction(function.scope, type)
        fun has(annotation: String) = Annotations.has(function, parameter, annotation)
        val explicit = when {
            has(OwnershipNames.CONSUMES) -> Mode.OWNED
            has(OwnershipNames.EXCLUSIVE) -> Mode.EXCLUSIVE
            has(OwnershipNames.BORROWED) -> Mode.SHARED
            else -> null
        }
        if (parameter == function[Slot.DISPATCH_RECEIVER] && function.kind == NodeKind.CONSTRUCTOR) {
            val isView = types.ownership(checkNotNull(function.owner)) == Ownership.VIEW
            return Demand("this", if (isView) Mode.SHARED else Mode.ORDINARY)
        }
        if (parameter == function[Slot.DISPATCH_RECEIVER]) return Demand("this", if (ownership != Ownership.NONE || receiver == Mode.OWNED) receiver else Mode.RECEIVER)
        if (parameter == function[Slot.EXTENSION_RECEIVER]) {
            val isMain = function[Slot.DISPATCH_RECEIVER] < 0 || types.ownership(checkNotNull(function.owner)) == Ownership.NONE
            val isMarked = isMain && MARKS.any { has(function, it) }
            return Demand("this", explicit ?: if (ownership != Ownership.NONE || isMarked || receiver == Mode.OWNED) receiver.takeIf { isMain } ?: Mode.SHARED else Mode.RECEIVER)
        }
        val name = function.source.string(function.tree[parameter, Slot.NAME])
        val use = when {
            !isFunction -> null
            has(OwnershipNames.SEND) -> LambdaUse.SENT
            has(OwnershipNames.SYNC) -> LambdaUse.PARALLEL
            explicit != null || function.kind == NodeKind.CONSTRUCTOR && isArray(function.owner) -> LambdaUse.DURING_CALL
            else -> null
        }
        val implied = when (ownership) {
            Ownership.NONE -> Mode.ORDINARY
            Ownership.OWNED -> Mode.OWNED
            Ownership.VIEW -> Mode.SHARED
        }
        if (use != null) return Demand(name, if (explicit?.isBorrow == true) Mode.SHARED else explicit ?: implied, use, if (explicit == Mode.EXCLUSIVE) Mode.EXCLUSIVE else Mode.SHARED)
        return Demand(name, explicit ?: implied)
    }

    private fun isArray(type: Declaration?): Boolean = type != null && ArrayType.of(type.name) != null

    private fun result(function: Declaration, declared: Ownership): Mode {
        val borrowed = if (has(function, OwnershipNames.EXCLUSIVE)) Mode.EXCLUSIVE else Mode.SHARED
        return when {
            has(function, OwnershipNames.OWNED) -> Mode.OWNED
            has(function, OwnershipNames.BORROWED) -> borrowed
            function.kind == NodeKind.CONSTRUCTOR -> when (types.ownership(checkNotNull(function.owner))) {
                Ownership.NONE -> Mode.ORDINARY
                Ownership.OWNED -> Mode.OWNED
                Ownership.VIEW -> if (function.parameters.any { Annotations.has(function, it, OwnershipNames.EXCLUSIVE) }) Mode.EXCLUSIVE else Mode.SHARED
            }
            declared == Ownership.VIEW -> borrowed
            declared == Ownership.NONE -> Mode.ORDINARY
            function.parent?.kind == NodeKind.PROPERTY -> borrowed
            else -> Mode.OWNED
        }
    }

    companion object {
        const val CLOSEABLE = "kotlin/AutoCloseable"
        const val CLOSE_FINALLY = "kotlin/closeFinally"
        private const val COLLECTIONS = "kotlin.collections"
        private val READS = setOf(
            "get", "size", "iterator", "indices", "lastIndex", "getOrNull", "contains", "indexOf", "lastIndexOf", "isEmpty", "isNotEmpty", "first", "last", "firstOrNull", "lastOrNull",
            "sum", "average", "max", "min", "maxOrNull", "minOrNull", "joinToString", "contentEquals", "contentHashCode", "contentToString",
        )
        private val COPIES = listOf(
            "toList", "toMutableList", "toSet", "toMutableSet", "toHashSet", "toMap", "toMutableMap", "toTypedArray", "copyOf", "copyOfRange",
            "sorted", "sortedDescending", "sortedWith", "sortedArray", "reversed", "distinct", "shuffled", "take", "takeLast", "drop", "dropLast", "plus", "minus", "chunked",
            "union", "intersect", "subtract", "toIntArray", "toLongArray", "toFloatArray", "toDoubleArray", "toByteArray", "toCharArray", "toBooleanArray",
        ).mapTo(HashSet()) { "$COLLECTIONS/$it" }
        private val MARKS = listOf(OwnershipNames.BORROWED, OwnershipNames.EXCLUSIVE, OwnershipNames.CONSUMES)
    }
}
