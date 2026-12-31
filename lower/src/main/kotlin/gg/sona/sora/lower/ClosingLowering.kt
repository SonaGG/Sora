package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.lower.ownership.Spot
import gg.sona.sora.lower.ownership.ir.Closer
import gg.sona.sora.lower.ownership.ir.ClosingPlan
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
    val depth: Int get() = regions.depth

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
        val local = function.locals.find(symbol)
        enter(Spot(source, symbol), closer, plan.isFilled(source, symbol), local.representation) { function.locals.value(local) }
    }

    fun hold(call: Int, node: Int, value: Int, representation: Representation) {
        val closer = plan.holder(source, tree, call, node) ?: return
        if (flow.isReachable) enter(ClosingPlan.held(source, tree, call, node), closer, isFilled = true, representation) { value }
    }

    fun construct(constructor: Declaration?, delegated: Declaration) {
        val owner = constructor?.owner ?: return
        if (plan.isEmpty || !flow.isReachable || program.types.isUnboxed(owner)) return
        val self = function.locals.self
        val complete = constructor[Slot.SYMBOL]
        plan.closer(source, complete)?.let { enter(Spot(source, complete), it, isFilled = true, Representation.REFERENCE, closesOnExit = false) { self } }
        if (delegated.owner === owner) return
        for (field in owner.fields) {
            val closer = plan.closer(source, field[Slot.SYMBOL]) ?: continue
            val slot = program.shapes.of(owner).slot(field)
            enter(Spot(source, field[Slot.SYMBOL]), closer, isFilled = false, slot.representation, closesOnExit = false) { function.members.load(self, slot) }
        }
    }

    fun store(field: Declaration) {
        if (!plan.isEmpty) own(regions.closing(Spot(field.source, field[Slot.SYMBOL])))
    }

    fun refill(node: Int) = own(plan.refilledBy(source, tree, node)?.let(regions::closing))

    fun replaced(node: Int): Closer? = plan.replacedBy(source, tree, node)

    fun isFilled(field: Declaration): Int? = regions.closing(Spot(field.source, field[Slot.SYMBOL]))?.let { flow.read(it.isOwned) }

    fun closeOld(value: Int, representation: Representation, wasFilled: Int?, closer: Closer) {
        val isOwned = wasFilled ?: truth(true)
        when (builder.constant(isOwned)) {
            0L -> Unit
            null -> whenever(isOwned) { close(closer, value, representation) }
            else -> close(closer, value, representation)
        }
    }

    private fun own(region: ClosingRegion?) {
        if (region != null && flow.isReachable) flow.write(region.isOwned, truth(true))
    }

    private fun enter(owner: Spot, closer: Closer, isFilled: Boolean, representation: Representation, closesOnExit: Boolean = true, value: () -> Int) {
        val isOwned = flow.declare(truth(isFilled), Representation.BOOLEAN)
        val region = ClosingRegion(this, owner, closer, isOwned, flow.join(), flow.handler, representation, closesOnExit, value)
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

    fun giveFrom(depth: Int) {
        if (regions.depth == depth) return
        regions.closingFrom(depth).forEach(::give)
        leave(depth, Flow.NONE, Representation.UNIT)
    }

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

    private fun closeOwned(region: ClosingRegion) = close(region.closer, region.value(), region.representation)

    private fun close(closer: Closer, value: Int, representation: Representation) {
        val call = { calls.close(closer, value, representation) }
        if (!closer.isNullable || representation != Representation.REFERENCE) return call()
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
            region.finish()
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
