package gg.sona.sora.lower.manual

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.Annotations
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.FunctionInterfaces
import gg.sona.sora.lower.Resolver
import gg.sona.sora.lower.ownership.Ownership
import gg.sona.sora.lower.ownership.ir.Contracts
import gg.sona.sora.lower.ownership.ir.OwnershipNames
import gg.sona.sora.lower.ownership.ir.TypeFacts

internal class ManualStorage(resolver: Resolver, private val emptying: Set<Declaration>) {
    private val types = TypeFacts(resolver)
    private val contracts = Contracts(types)

    fun isOwned(type: Declaration): Boolean = types.ownership(type) == Ownership.OWNED

    fun isPermanent(function: Declaration): Boolean =
        function.source.unit == ManualNames.EXCEPTIONS && function[Slot.BODY] != IrTree.NONE || Annotations.has(function, ManualNames.PERMANENT)

    fun isReleasedBy(function: Declaration): Boolean {
        if (function.kind != NodeKind.FUNCTION || function[Slot.BODY] == IrTree.NONE || function.isSuspend || function.isSynthetic) return false
        val owner = function.owner ?: return false
        if (!isOwned(owner) || Annotations.has(owner, ManualNames.COUNTED)) return false
        return contracts.isClosing(function) || function in emptying
    }

    fun lends(function: Declaration, parameter: Int): Boolean =
        isLambda(function, parameter) && !contracts.of(function).result.isBorrow && BORROWS.any { Annotations.has(function, parameter, it) } && !Annotations.has(function, parameter, OwnershipNames.SEND)

    fun gives(function: Declaration, parameter: Int): Boolean =
        isLambda(function, parameter) && Annotations.has(function, parameter, ManualNames.RECLAIMED)

    private fun isLambda(function: Declaration, parameter: Int): Boolean = FunctionInterfaces.isInterface(types.name(function.scope, function.tree[parameter, Slot.TYPE]))

    private companion object {
        val BORROWS = listOf(OwnershipNames.BORROWED, OwnershipNames.EXCLUSIVE, OwnershipNames.SYNC)
    }
}
