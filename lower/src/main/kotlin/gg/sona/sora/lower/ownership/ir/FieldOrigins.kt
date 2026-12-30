package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.lower.Annotations
import gg.sona.sora.lower.Declaration

internal class FieldOrigins {
    fun isGiven(type: Declaration, field: Declaration): Boolean {
        if (field[Slot.INITIALIZER] == IrTree.NONE) return true
        val tree = IrTree()
        val value = field.source.file.expressionBody(field[Slot.INITIALIZER], field[Slot.START_OFFSET], IrDecoder(tree))
        if (tree.kind(value) == NodeKind.CALL) return GETTER in field.source.name(SymbolReference(tree[value, Slot.SYMBOL]))
        if (tree.kind(value) != NodeKind.GET_VALUE) return tree.kind(value) !in CREATIONS
        return type.members.filter { it.kind == NodeKind.CONSTRUCTOR }.none { constructor ->
            constructor.parameters.any { constructor.tree[it, Slot.SYMBOL] == tree[value, Slot.SYMBOL] && Annotations.has(constructor, it, OwnershipNames.CONSUMES) }
        }
    }

    private companion object {
        const val GETTER = "<get-"
        val CREATIONS = setOf(NodeKind.CONSTRUCTOR_CALL, NodeKind.CONST)
    }
}
