package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class ControlLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val flow = context.flow
    private val regions = context.regions
    private val attempts = TryLowering(context, function)
    private val iterations = ForLoopLowering(context, function, this)
    var onReturn: ((Int) -> Boolean)? = null
    private val blocks = HashMap<Int, BlockTarget>()
    private val loops = HashMap<Int, LoopTargets>()

    fun lower(node: Int): Int = when (tree.kind(node)) {
        NodeKind.RETURNABLE_BLOCK -> returnableBlock(node, function.representation(node))
        NodeKind.WHEN -> choose(node, function.representation(node))
        NodeKind.WHILE -> whileLoop(node)
        NodeKind.DO_WHILE -> doWhileLoop(node)
        NodeKind.RETURN -> leave(node)
        NodeKind.INLINED_FUNCTION_BLOCK -> inlined(node, function.representation(node))
        NodeKind.TRY -> attempts.lower(node)
        else -> leaveLoop(node)
    }

    fun yieldsReference(node: Int): Boolean = function.representation(node).isPrimitive && when (tree.kind(node)) {
        NodeKind.CALL -> program.resolver.declared(context.scope, context.symbol(node))?.let(program.types::ofReturn) == Representation.REFERENCE
        NodeKind.BLOCK -> context.children(node, Slot.STATEMENTS).lastOrNull()?.let(::yieldsReference) == true
        NodeKind.WHEN -> context.children(node, Slot.BRANCHES).any { yieldsReference(tree[it, Slot.VALUE]) }
        else -> false
    }

    fun lowerReference(node: Int): Int =
        if (tree.kind(node) == NodeKind.WHEN) choose(node, Representation.REFERENCE) else block(node, Representation.REFERENCE)

    fun lowerAs(node: Int, representation: Representation): Int = when (tree.kind(node)) {
        NodeKind.GET_VALUE -> function.locals.read(node, representation)
        NodeKind.TYPE_OPERATOR -> function.casts.forward(node, representation)
        NodeKind.RETURNABLE_BLOCK -> returnableBlock(node, representation)
        NodeKind.WHEN -> choose(node, representation)
        NodeKind.INLINED_FUNCTION_BLOCK -> inlined(node, representation)
        else -> block(node, representation)
    }

    private fun inlined(node: Int, representation: Representation): Int =
        context.trace?.inlined(tree, node) { block(node, representation) } ?: block(node, representation)

    fun block(node: Int, representation: Representation = function.representation(node)): Int {
        if (tree.kind(node) == NodeKind.BLOCK && iterations.lower(node)) return Flow.NONE
        return function.closings.scoped(representation) { statements(node, representation) }
    }

    private fun statements(node: Int, representation: Representation): Int {
        var value = Flow.NONE
        tree.forEachChild(node, Slot.STATEMENTS) { statement ->
            if (tree.next(statement) == IrTree.NONE && representation.isValue && isExpression(statement)) {
                value = function.lower(statement, representation)
            } else {
                function.lowerStatement(statement)
            }
        }
        return value
    }

    fun openBlock(symbol: Int, representation: Representation): Join =
        flow.join(representation).also { blocks[symbol] = BlockTarget(it, regions.depth) }

    private fun returnableBlock(node: Int, representation: Representation): Int {
        val join = openBlock(tree[node, Slot.SYMBOL], representation)
        flow.jump(join, block(node, representation))
        return flow.place(join)
    }

    private fun choose(node: Int, representation: Representation): Int {
        val join = flow.join(representation)
        tree.forEachChild(node, Slot.BRANCHES) { branch ->
            if (!flow.isReachable) return@forEachChild
            val condition = tree[branch, Slot.CONDITION]
            if (isTrue(condition)) {
                flow.jump(join, outcome(node, branch, representation))
                return@forEachChild
            }
            val value = function.lower(condition, Representation.BOOLEAN)
            if (!flow.isReachable) return@forEachChild
            when (if (program.collects) null else context.builder.constant(value)) {
                0L -> return@forEachChild
                null -> Unit
                else -> return@forEachChild flow.jump(join, function.lower(tree[branch, Slot.VALUE], representation))
            }
            val otherwise = flow.split(value)
            flow.jump(join, outcome(node, branch, representation))
            flow.enterFalse(otherwise)
        }
        flow.jump(join)
        return flow.place(join)
    }

    private fun outcome(node: Int, branch: Int, representation: Representation): Int =
        function.lower(tree[branch, Slot.VALUE], representation).let { if (representation.isReference) context.program.trusted.narrow(context, node, it) else it }

    private fun whileLoop(node: Int): Int {
        val targets = targets(node)
        val loop = flow.openLoop()
        if (isTrue(tree[node, Slot.CONDITION])) {
            body(node, targets)
            flow.closeLoop(loop)
            return flow.place(targets.onBreak)
        }
        val condition = function.lower(tree[node, Slot.CONDITION], Representation.BOOLEAN)
        if (flow.isReachable) {
            val exit = flow.split(condition)
            body(node, targets)
            flow.closeLoop(loop)
            flow.enterFalse(exit)
            flow.jump(targets.onBreak)
        } else {
            flow.closeLoop(loop)
        }
        return flow.place(targets.onBreak)
    }

    private fun doWhileLoop(node: Int): Int {
        val targets = targets(node)
        val loop = flow.openLoop()
        body(node, targets)
        if (isTrue(tree[node, Slot.CONDITION])) {
            flow.closeLoop(loop)
            return flow.place(targets.onBreak)
        }
        val condition = function.lower(tree[node, Slot.CONDITION], Representation.BOOLEAN)
        if (flow.isReachable) {
            val exit = flow.split(condition)
            flow.closeLoop(loop)
            flow.enterFalse(exit)
            flow.jump(targets.onBreak)
        } else {
            flow.closeLoop(loop)
        }
        return flow.place(targets.onBreak)
    }

    fun targets(node: Int) = LoopTargets(flow.join(), flow.openJoin(), regions.depth).also { loops[tree[node, Slot.LOOP_ID]] = it }

    private fun body(node: Int, targets: LoopTargets) {
        val body = tree[node, Slot.LOOP_BODY]
        if (body != IrTree.NONE) function.lowerStatement(body)
        flow.jump(targets.onContinue)
        flow.place(targets.onContinue)
    }

    private fun leave(node: Int): Int {
        val block = blocks[tree[node, Slot.SYMBOL]]
        if (block == null && regions.depth == 0 && onReturn?.invoke(tree[node, Slot.VALUE]) == true) return Flow.NONE
        if (block == null) {
            val value = function.lowerResult(tree[node, Slot.VALUE])
            regions.unwindTo(0)
            function.returnValue(value)
        } else {
            val value = function.lower(tree[node, Slot.VALUE], block.join.representation)
            regions.unwindTo(block.depth)
            flow.jump(block.join, value)
        }
        return Flow.NONE
    }

    private fun leaveLoop(node: Int): Int {
        val targets = loops.getValue(tree[node, Slot.LOOP_ID])
        regions.unwindTo(targets.depth)
        flow.jump(if (tree.kind(node) == NodeKind.BREAK) targets.onBreak else targets.onContinue)
        return Flow.NONE
    }

    private fun isExpression(node: Int): Boolean = tree.kind(node) != NodeKind.VARIABLE

    fun isTrue(node: Int): Boolean =
        tree.kind(node) == NodeKind.CONST && tree[node, Slot.CONST_KIND] == ConstKind.BOOLEAN.ordinal && tree[node, Slot.CONST_LOW] != 0
}
