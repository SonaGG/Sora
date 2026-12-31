package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ForLoopLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val control: ControlLowering,
) {
    private val tree = context.tree
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun lower(node: Int): Boolean {
        if (!context.source.isForLoop(tree[node, Slot.ORIGIN])) return false
        val iterator = tree[node, Slot.STATEMENTS]
        val call = tree[iterator, Slot.INITIAL_VALUE]
        val loop = tree.next(iterator)
        if (tree.kind(call) != NodeKind.CALL || tree.kind(loop) != NodeKind.WHILE) return false
        val iterated = tree[call, Slot.ARGUMENTS]
        val variable = tree[tree[loop, Slot.LOOP_BODY], Slot.STATEMENTS]
        val name = context.source.name(context.symbol(call))
        val arrayType = if (name.endsWith(ITERATOR)) ArrayType.of(name.removeSuffix(ITERATOR)) else null
        return when {
            function.lists.accepts(name) -> true.also { function.lists.lower(iterator, loop) }
            arrayType != null -> true.also { overArray(iterated, arrayType, loop, variable) }
            name !in RANGE_ITERATORS -> false
            tree.kind(iterated) == NodeKind.CALL && overRange(iterated, loop, variable) -> true
            else -> !context.program.collects && overProgression(iterated, checkNotNull(RANGE_ITERATORS[name]), loop, variable)
        }
    }

    private fun overArray(node: Int, type: ArrayType, loop: Int, variable: Int) {
        val array = function.lower(node, Representation.REFERENCE)
        if (!flow.isReachable) return
        val zero = builder.const(MirType.I32, 0)
        count(zero, heap.arrayLength(array), CountingOrder.UNTIL, Representation.INT, loop) { index ->
            val address = builder.index(builder.offset(array, type.dataOffset, FieldTable.ELEMENTS), index, type.element.size)
            val element = heap.load(address, type.element, AliasGroup.elements(type.element.kind))
            val representation = function.representation(variable)
            if (context.program.checksCasts && type.element.isReference) {
                function.casts.check(element, TypeBounds.UNKNOWN, function.casts.bounds(variable), acceptsNull = !representation.isPrimitive)
            }
            function.bind(tree[variable, Slot.SYMBOL], function.coerce(element, type.element, representation), representation)
            tree.next(variable)
        }
    }

    private fun overRange(node: Int, loop: Int, variable: Int): Boolean {
        val name = context.source.name(context.symbol(node))
        val representation = function.representation(variable)
        val arguments = context.children(node, Slot.ARGUMENTS)
        if (representation !in COUNTERS) return false
        if (name == INDICES) return overIndices(arguments.single(), loop, variable)
        val order = ORDERS[name.substringAfterLast('/').substringAfterLast('.')] ?: return false
        if (arguments.size != 2 || arguments.any { function.representation(it) != representation }) return false
        val first = function.lower(arguments[0], representation)
        val last = function.lower(arguments[1], representation)
        if (flow.isReachable) count(first, last, order, representation, loop) { bindCounter(variable, it, representation) }
        return true
    }

    private fun overIndices(node: Int, loop: Int, variable: Int): Boolean {
        ArrayType.of(context.program.types.className(context.scope, tree[node, Slot.TYPE])) ?: return false
        val array = function.lower(node, Representation.REFERENCE)
        if (!flow.isReachable) return true
        val zero = builder.const(MirType.I32, 0)
        count(zero, heap.arrayLength(array), CountingOrder.UNTIL, Representation.INT, loop) { bindCounter(variable, it, Representation.INT) }
        return true
    }

    private fun overProgression(node: Int, element: String, loop: Int, variable: Int): Boolean {
        val representation = function.representation(variable)
        if (representation !in COUNTERS) return false
        val progression = function.lower(node, Representation.REFERENCE)
        if (!flow.isReachable) return true
        val slots = context.program.shapes.of(context.program.resolver.classNamed("kotlin.ranges", "${element}Progression")).all
        val (first, last, step) = listOf("first", "last", "step").map { name -> heap.load(progression, slots.first { it.declaration?.parent?.simpleName == name }) }
        val zero = builder.const(if (element == "Long") MirType.I64 else MirType.I32, 0)
        val isUnsigned = representation == Representation.CHAR
        val rises = builder.binary(MirOp.AND, builder.compare(IntPredicate.SGT, step, zero), builder.compare(CountingOrder.THROUGH.entry(isUnsigned), first, last))
        val falls = builder.binary(MirOp.AND, builder.compare(IntPredicate.SLT, step, zero), builder.compare(CountingOrder.DOWN_TO.entry(isUnsigned), first, last))
        val change = if (isUnsigned) builder.convert(MirOp.TRUNC, step, representation.type) else step
        count(first, last, CountingOrder.THROUGH, representation, loop, builder.binary(MirOp.OR, rises, falls), change) { bindCounter(variable, it, representation) }
        return true
    }

    private fun bindCounter(variable: Int, value: Int, representation: Representation): Int {
        function.bind(tree[variable, Slot.SYMBOL], value, representation)
        return tree.next(variable)
    }

    private inline fun count(
        first: Int,
        last: Int,
        order: CountingOrder,
        representation: Representation,
        node: Int,
        entry: Int = Flow.NONE,
        step: Int = Flow.NONE,
        enter: (Int) -> Int,
    ) {
        val isUnsigned = representation == Representation.CHAR
        val targets = control.targets(node)
        val guard = flow.split(if (entry == Flow.NONE) builder.compare(order.entry(isUnsigned), first, last) else entry)
        val counter = flow.declare(first, representation)
        val loop = flow.openLoop()
        val value = flow.read(counter)
        var statement = enter(value)
        function.closings.scoped(Representation.UNIT) {
            while (statement != IrTree.NONE) {
                function.lowerStatement(statement)
                statement = tree.next(statement)
            }
            Flow.NONE
        }
        flow.jump(targets.onContinue)
        flow.place(targets.onContinue)
        if (flow.isReachable) advance(counter, value, last, order, representation, isUnsigned, step, loop, targets) else flow.closeLoop(loop)
        flow.enterFalse(guard)
        flow.jump(targets.onBreak)
        flow.place(targets.onBreak)
    }

    private fun advance(
        counter: Int,
        value: Int,
        last: Int,
        order: CountingOrder,
        representation: Representation,
        isUnsigned: Boolean,
        step: Int,
        loop: Loop,
        targets: LoopTargets,
    ) {
        val next = builder.binary(if (order == CountingOrder.DOWN_TO) MirOp.SUB else MirOp.ADD, value, if (step == Flow.NONE) builder.const(representation.type, 1) else step)
        val continues = when (order) {
            CountingOrder.UNTIL -> builder.compare(order.entry(isUnsigned), next, last)
            else -> builder.compare(IntPredicate.NE, value, last)
        }
        flow.write(counter, next)
        val exit = flow.split(continues)
        flow.closeLoop(loop)
        flow.enterFalse(exit)
        flow.jump(targets.onBreak)
    }

    private companion object {
        const val ITERATOR = ".iterator"
        const val INDICES = "kotlin.collections/indices.<get-indices>"
        val RANGE_ITERATORS = listOf("Int", "Long", "Char").flatMap { listOf("Range", "Progression").map { kind -> "kotlin.ranges/$it$kind.iterator" to it } }.toMap()
        val COUNTERS = setOf(Representation.INT, Representation.LONG, Representation.CHAR)
        val ORDERS = mapOf(
            "rangeTo" to CountingOrder.THROUGH,
            "rangeUntil" to CountingOrder.UNTIL,
            "until" to CountingOrder.UNTIL,
            "downTo" to CountingOrder.DOWN_TO,
        )
    }
}
