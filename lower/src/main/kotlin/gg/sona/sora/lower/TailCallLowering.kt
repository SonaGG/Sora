package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator

internal class TailCallLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val calls: CallLowering,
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
            if (isLast(statement) && isTailCall(statement)) lowerTail(statement) else function.lowerStatement(statement)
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
                if (isLast(statement)) lowerTail(statement) else function.lowerStatement(statement)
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
        val values = IntArray(target.parameters.size)
        target.parameters.forEachIndexed { index, parameter ->
            if (parameter !in variables || isMissing(nodes, index)) return@forEachIndexed
            values[index] = function.lower(nodes[index], program.types.ofParameter(target, parameter))
            if (!flow.isReachable) return
        }
        val isComplete = target.parameters.indices.none { isMissing(nodes, it) } || lowerDefaults(nodes, values)
        if (!isComplete) return
        target.parameters.forEachIndexed { index, parameter -> variables[parameter]?.let { flow.write(it, values[index]) } }
        flow.jump(onContinue)
    }

    private fun isLast(statement: Int): Boolean {
        val next = tree.next(statement)
        if (next == IrTree.NONE) return true
        val leaves = tree.kind(next) == NodeKind.RETURN && tree[next, Slot.SYMBOL] == target[Slot.SYMBOL]
        return leaves && tree.kind(tree[next, Slot.VALUE]) == NodeKind.GET_OBJECT && program.types.ofReturn(target) == Representation.UNIT
    }

    private fun lowerDefaults(nodes: List<Int>, values: IntArray): Boolean {
        val current = variables.keys.associate { target.tree[it, Slot.SYMBOL] to function.locals.find(target.tree[it, Slot.SYMBOL]) }
        target.parameters.forEachIndexed { index, parameter ->
            if (parameter !in variables) return@forEachIndexed
            val representation = program.types.ofParameter(target, parameter)
            if (isMissing(nodes, index)) values[index] = default(parameter, representation)
            if (!flow.isReachable) return false
            function.bind(target.tree[parameter, Slot.SYMBOL], values[index], representation)
        }
        current.forEach(function.locals::declare)
        return true
    }

    private fun default(parameter: Int, representation: Representation): Int {
        val vararg = calls.omittedVararg(target, parameter) ?: return function.lower(context.initializer(target, parameter), representation)
        return context.builder.objectAddress(program.arrays.empty(vararg))
    }

    private fun isMissing(nodes: List<Int>, index: Int): Boolean = index >= nodes.size || tree.kind(nodes[index]) == NodeKind.MISSING

    private fun isTailCall(node: Int): Boolean = when (tree.kind(node)) {
        NodeKind.CALL -> isSelfCall(node)
        NodeKind.WHEN -> context.children(node, Slot.BRANCHES).any { isTailCall(tree[it, Slot.VALUE]) }
        NodeKind.BLOCK, NodeKind.COMPOSITE -> context.children(node, Slot.STATEMENTS).any { isLast(it) && isTailCall(it) }
        NodeKind.TYPE_OPERATOR -> TypeOperator.entries[tree[node, Slot.OPERATOR]] in IMPLICIT && isTailCall(tree[node, Slot.VALUE])
        else -> false
    }

    private fun isSelfCall(node: Int): Boolean {
        if (tree[node, Slot.SUPER] != IrTree.NONE || calls.isBuiltin(node) || context.resolve(node) !== target) return false
        val nodes = context.children(node, Slot.ARGUMENTS)
        val isProvided = target.parameters.withIndex().all { (index, parameter) ->
            !isMissing(nodes, index) || target.tree[parameter, Slot.INITIALIZER] != IrTree.NONE || calls.omittedVararg(target, parameter) != null
        }
        if (!isProvided) return false
        return target[Slot.DISPATCH_RECEIVER] == IrTree.NONE || isReceiver(nodes.first())
    }

    private fun isReceiver(node: Int): Boolean = when (tree.kind(node)) {
        NodeKind.GET_VALUE -> function.locals.find(tree[node, Slot.SYMBOL]).value == function.locals.self
        NodeKind.GET_OBJECT -> context.resolve(node) === target.owner
        else -> false
    }

    private companion object {
        val IMPLICIT = setOf(TypeOperator.IMPLICIT_CAST, TypeOperator.IMPLICIT_COERCION_TO_UNIT)
    }
}
