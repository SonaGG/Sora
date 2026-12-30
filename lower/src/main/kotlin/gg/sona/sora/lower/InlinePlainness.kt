package gg.sona.sora.lower

import gg.sona.sora.klib.ChildSlots
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator

internal class InlinePlainness(private val inlining: NameInlining) {
    private val known = HashMap<Declaration, Boolean>()

    fun of(callee: Declaration): Boolean = known[callee] ?: run {
        known[callee] = false
        val lambdas = callee.parameters.filter { inlining.accepts(callee, it) }.mapTo(HashSet()) { callee.tree[it, Slot.SYMBOL] }
        val code = NamedCode(callee.source, callee.tree, LocalNames())
        var isPlain = true
        for (node in callee.parameters + callee.node) code.body(node) { isPlain = isPlain && isPlain(this, it, lambdas) }
        isPlain.also { known[callee] = it }
    }

    private fun isPlain(code: NamedCode, node: Int, lambdas: Set<Int>): Boolean {
        val tree = code.tree
        val kind = tree.kind(node)
        if (kind in NAMED) return false
        if (kind == NodeKind.GET_VALUE) return tree[node, Slot.SYMBOL] !in lambdas
        if (kind == NodeKind.TYPE_OPERATOR && tree[node, Slot.OPERATOR] == TypeOperator.SAM_CONVERSION.ordinal) return false
        var skipped = IrTree.NONE
        if (kind == NodeKind.CALL) {
            if (inlining.callee(code, node)?.let(::of) == false) return false
            if (inlining.isInvocation(code, node)) skipped = tree[node, Slot.ARGUMENTS]
        }
        for (slot in ChildSlots.of(kind)) tree.forEachChild(node, slot) { if (it != skipped && !isPlain(code, it, lambdas)) return false }
        return true
    }

    private companion object {
        val NAMED = setOf(
            NodeKind.CLASS, NodeKind.FUNCTION, NodeKind.LOCAL_DELEGATED_PROPERTY, NodeKind.RICH_FUNCTION_REFERENCE, NodeKind.RICH_PROPERTY_REFERENCE,
        )
    }
}
