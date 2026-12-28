package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class ControlLowering(private val function: FunctionLowering, private val tree: IrTree, private val flow: Flow) {
    private val blocks = HashMap<Int, Join>()
    private val loops = HashMap<Int, LoopTargets>()

    fun lower(node: Int): Int = when (tree.kind(node)) {
        NodeKind.RETURNABLE_BLOCK -> returnableBlock(node)
        NodeKind.WHEN -> choose(node)
        NodeKind.WHILE -> whileLoop(node)
        NodeKind.DO_WHILE -> doWhileLoop(node)
        NodeKind.RETURN -> leave(node)
        else -> leaveLoop(node)
    }

    fun block(node: Int): Int {
        val representation = function.representation(node)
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

    private fun returnableBlock(node: Int): Int {
        val join = flow.join(function.representation(node))
        blocks[tree[node, Slot.SYMBOL]] = join
        flow.jump(join, block(node))
        return flow.place(join)
    }

    private fun choose(node: Int): Int {
        val representation = function.representation(node)
        val join = flow.join(representation)
        tree.forEachChild(node, Slot.BRANCHES) { branch ->
            if (!flow.isReachable) return@forEachChild
            val condition = tree[branch, Slot.CONDITION]
            if (isTrue(condition)) {
                flow.jump(join, function.lower(tree[branch, Slot.VALUE], representation))
                return@forEachChild
            }
            val value = function.lower(condition, Representation.BOOLEAN)
            if (!flow.isReachable) return@forEachChild
            val otherwise = flow.split(value)
            flow.jump(join, function.lower(tree[branch, Slot.VALUE], representation))
            flow.enterFalse(otherwise)
        }
        flow.jump(join)
        return flow.place(join)
    }

    private fun whileLoop(node: Int): Int {
        val targets = targets(node)
        val loop = flow.openLoop()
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

    private fun targets(node: Int) = LoopTargets(flow.join(), flow.openJoin()).also { loops[tree[node, Slot.LOOP_ID]] = it }

    private fun body(node: Int, targets: LoopTargets) {
        val body = tree[node, Slot.LOOP_BODY]
        if (body != IrTree.NONE) function.lowerStatement(body)
        flow.jump(targets.onContinue)
        flow.place(targets.onContinue)
    }

    private fun leave(node: Int): Int {
        val block = blocks[tree[node, Slot.SYMBOL]]
        if (block == null) {
            function.returnFrom(tree[node, Slot.VALUE])
        } else {
            flow.jump(block, function.lower(tree[node, Slot.VALUE], block.representation))
        }
        return Flow.NONE
    }

    private fun leaveLoop(node: Int): Int {
        val targets = loops.getValue(tree[node, Slot.LOOP_ID])
        flow.jump(if (tree.kind(node) == NodeKind.BREAK) targets.onBreak else targets.onContinue)
        return Flow.NONE
    }

    private fun isExpression(node: Int): Boolean = tree.kind(node) != NodeKind.VARIABLE

    private fun isTrue(node: Int): Boolean =
        tree.kind(node) == NodeKind.CONST && tree[node, Slot.CONST_KIND] == ConstKind.BOOLEAN.ordinal && tree[node, Slot.CONST_LOW] != 0
}
