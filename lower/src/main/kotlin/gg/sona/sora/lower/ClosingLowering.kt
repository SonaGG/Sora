package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.lower.ownership.Spot
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirType

internal class ClosingLowering(private val context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering) {
    private val program = context.program
    private val plan = program.closings
    private val source = context.source
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val regions = context.regions
    private var lent = IrTree.NONE
    private var lentOwner: ClosingRegion? = null

    inline fun scoped(representation: Representation, action: () -> Int): Int {
        val depth = regions.depth
        val value = action()
        return if (regions.depth == depth) value else leave(depth, value, representation)
    }

    fun lowerStatements(declaration: Declaration, body: Int) {
        scoped(Representation.UNIT) {
            if (!plan.isEmpty && declaration.kind != NodeKind.ANONYMOUS_INITIALIZER) for (parameter in declaration.parameters) open(declaration.tree[parameter, Slot.SYMBOL])
            tree.forEachChild(body, Slot.STATEMENTS, function::lowerStatement)
            Flow.NONE
        }
    }

    fun isOwner(symbol: Int): Boolean = plan.closer(source, symbol) != null

    fun open(symbol: Int) {
        val closer = plan.closer(source, symbol) ?: return
        if (!flow.isReachable) return
        val isOwned = flow.declare(truth(plan.isFilled(source, symbol)), Representation.BOOLEAN)
        val region = ClosingRegion(this, Spot(source, symbol), closer, isOwned, flow.join(), flow.handler)
        regions.enter(region)
        flow.handler = region.onFailure
    }

    fun read(node: Int) {
        val owner = plan.movedBy(source, tree, node) ?: return
        if (!flow.isReachable) return
        val region = find(owner, node)
        if (node == lent) lentOwner = region else flow.write(region.isOwned, truth(false))
    }

    inline fun lend(node: Int, action: () -> Int): Int {
        val outer = lent
        lent = withoutCasts(node)
        return action().also { lent = outer }
    }

    fun takeLent(): ClosingRegion? = lentOwner.also { lentOwner = null }

    fun give(region: ClosingRegion) = flow.write(region.isOwned, truth(false))

    fun replace(node: Int): ClosingRegion? {
        val symbol = tree[node, Slot.SYMBOL]
        if (!isOwner(symbol)) return null
        return find(Spot(source, symbol), node).also(::close)
    }

    fun fill(region: ClosingRegion, node: Int) = flow.write(region.isOwned, truth(plan.isFilled(source, tree, node)))

    fun close(region: ClosingRegion) {
        if (!flow.isReachable) return
        val isOwned = flow.read(region.isOwned)
        val known = builder.constant(isOwned)
        if (known == 0L) return
        flow.write(region.isOwned, truth(false))
        if (known == null) whenever(isOwned) { closeOwned(region) } else closeOwned(region)
    }

    private fun closeOwned(region: ClosingRegion) {
        val local = function.locals.find(region.owner.symbol)
        val value = function.locals.value(local)
        val callee = region.closer.function
        val call = { calls.close(callee, value, local.representation) }
        if (!region.closer.isNullable || local.representation != Representation.REFERENCE) return call()
        whenever(builder.compare(IntPredicate.NE, value, builder.nullRef()), call)
    }

    private inline fun whenever(condition: Int, action: () -> Unit) {
        val done = flow.join()
        val otherwise = flow.split(condition)
        action()
        flow.jump(done)
        flow.enterFalse(otherwise)
        flow.jump(done)
        flow.place(done)
    }

    private fun leave(depth: Int, result: Int, representation: Representation): Int {
        var value = result
        while (regions.depth > depth) {
            val region = regions.leave() as ClosingRegion
            flow.handler = region.outerHandler
            close(region)
            if (region.onFailure.edges.isEmpty()) continue
            val normal = flow.join(representation)
            flow.jump(normal, value)
            flow.place(region.onFailure)
            val exception = context.heap.exception()
            close(region)
            if (flow.isReachable) flow.fail(program.runtime.throwException, exception)
            value = flow.place(normal)
        }
        return value
    }

    private fun find(owner: Spot, node: Int): ClosingRegion = regions.closing(owner)
        ?: throw UnclosableValueException(source.name(context.reference(owner.symbol)), "${source.lines.path}:${source.lines.line(tree[node, Slot.START_OFFSET])}")

    private fun withoutCasts(node: Int): Int {
        var value = node
        while (tree.kind(value) == NodeKind.TYPE_OPERATOR && tree[value, Slot.OPERATOR] == TypeOperator.IMPLICIT_CAST.ordinal) value = tree[value, Slot.VALUE]
        return value
    }

    private fun truth(value: Boolean): Int = builder.const(MirType.I1, if (value) 1 else 0)
}
