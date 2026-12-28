package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator

internal class TailCallLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val control: ControlLowering,
) {
    private val program = context.program
    private val tree = context.tree
    private val flow = context.flow
    private val variables = HashMap<Int, Int>()
    private lateinit var target: Declaration
    private lateinit var onContinue: Join

    fun lower(declaration: Declaration, body: Int) {
        target = declaration
        for (parameter in declaration.parameters) if (parameter != declaration[Slot.DISPATCH_RECEIVER]) declare(parameter)
        onContinue = flow.openJoin()
        val loop = flow.openLoop()
        control.onReturn = ::lowerReturn
        tree.forEachChild(body, Slot.STATEMENTS) { statement ->
            if (tree.next(statement) == IrTree.NONE && isTailCall(statement)) lowerTail(statement) else function.lowerStatement(statement)
        }
        function.finish()
        flow.place(onContinue)
        flow.closeLoop(loop)
    }

    private fun declare(parameter: Int) {
        val symbol = target.tree[parameter, Slot.SYMBOL]
        val current = function.locals.find(symbol)
        val variable = flow.declare(current.value, current.representation)
        variables[parameter] = variable
        function.locals.declare(symbol, Local(variable, isMutable = true, current.representation))
    }

    private fun lowerReturn(value: Int): Boolean = isTailCall(value).also { if (it) lowerTail(value) }

    private fun lowerTail(node: Int) {
        if (!flow.isReachable) return
        when (tree.kind(node)) {
            NodeKind.CALL -> if (isSelfCall(node)) repeat(node) else leave(node)
            NodeKind.WHEN -> choose(node)
            NodeKind.BLOCK, NodeKind.COMPOSITE -> tree.forEachChild(node, Slot.STATEMENTS) { statement ->
                if (tree.next(statement) == IrTree.NONE) lowerTail(statement) else function.lowerStatement(statement)
            }
            NodeKind.TYPE_OPERATOR -> if (isTailCall(node)) lowerTail(tree[node, Slot.VALUE]) else leave(node)
            NodeKind.VARIABLE, NodeKind.RETURN -> function.lowerStatement(node)
            else -> leave(node)
        }
    }

    private fun choose(node: Int) {
        tree.forEachChild(node, Slot.BRANCHES) { branch ->
            if (!flow.isReachable) return
            val condition = tree[branch, Slot.CONDITION]
            if (control.isTrue(condition)) return lowerTail(tree[branch, Slot.VALUE])
            val value = function.lower(condition, Representation.BOOLEAN)
            if (!flow.isReachable) return
            val otherwise = flow.split(value)
            lowerTail(tree[branch, Slot.VALUE])
            function.finish()
            flow.enterFalse(otherwise)
        }
    }

    private fun leave(node: Int) = function.returnValue(function.lowerResult(node))

    private fun repeat(node: Int) {
        val nodes = context.children(node, Slot.ARGUMENTS)
        val values = IntArray(nodes.size)
        target.parameters.forEachIndexed { index, parameter ->
            if (parameter !in variables) return@forEachIndexed
            values[index] = function.lower(nodes[index], program.types.ofParameter(target, parameter))
            if (!flow.isReachable) return
        }
        target.parameters.forEachIndexed { index, parameter -> variables[parameter]?.let { flow.write(it, values[index]) } }
        flow.jump(onContinue)
    }

    private fun isTailCall(node: Int): Boolean = when (tree.kind(node)) {
        NodeKind.CALL -> isSelfCall(node)
        NodeKind.WHEN -> context.children(node, Slot.BRANCHES).any { isTailCall(tree[it, Slot.VALUE]) }
        NodeKind.BLOCK, NodeKind.COMPOSITE -> context.children(node, Slot.STATEMENTS).lastOrNull()?.let(::isTailCall) == true
        NodeKind.TYPE_OPERATOR -> TypeOperator.entries[tree[node, Slot.OPERATOR]] in IMPLICIT && isTailCall(tree[node, Slot.VALUE])
        else -> false
    }

    private fun isSelfCall(node: Int): Boolean {
        if (tree[node, Slot.SUPER] != IrTree.NONE || context.resolve(node) !== target) return false
        val nodes = context.children(node, Slot.ARGUMENTS)
        if (nodes.size != target.parameters.size || nodes.any { tree.kind(it) == NodeKind.MISSING }) return false
        return target[Slot.DISPATCH_RECEIVER] == IrTree.NONE || isReceiver(nodes.first())
    }

    private fun isReceiver(node: Int): Boolean =
        tree.kind(node) == NodeKind.GET_VALUE && function.locals.find(tree[node, Slot.SYMBOL]).value == function.locals.self

    private companion object {
        val IMPLICIT = setOf(TypeOperator.IMPLICIT_CAST, TypeOperator.IMPLICIT_COERCION_TO_UNIT)
    }
}
