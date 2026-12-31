package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ListLoopLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow
    private val iterations = HashMap<Int, ListIteration>()
    private val storage: ArrayListFields get() = program.arrayList

    fun accepts(iterator: String): Boolean = iterator in ITERATORS

    fun lower(variable: Int, loop: Int) {
        val call = tree[variable, Slot.INITIAL_VALUE]
        val list = function.lower(tree[call, Slot.ARGUMENTS], Representation.REFERENCE)
        if (!flow.isReachable) return
        val symbol = tree[variable, Slot.SYMBOL]
        val outer = iterations.put(symbol, open(call, list))
        function.lowerStatement(loop)
        if (outer == null) iterations.remove(symbol) else iterations[symbol] = outer
    }

    fun hasNext(name: String, node: Int): Int? {
        val iteration = if (name in TESTS) iterationOf(node) else null
        return iteration?.let {
            choose(it, node, Representation.BOOLEAN) {
                builder.compare(IntPredicate.SLT, flow.read(it.position), heap.load(flow.read(it.source), storage.length))
            }
        }
    }

    fun next(name: String, node: Int): Int? {
        val iteration = if (name in STEPS) iterationOf(node) else null
        return iteration?.let { choose(it, node, Representation.REFERENCE) { element(it) } }
    }

    private fun open(call: Int, list: Int): ListIteration {
        val iteration = ListIteration(
            source = flow.declare(list, Representation.REFERENCE),
            position = flow.declare(constant(0), Representation.INT),
            modifications = flow.declare(constant(0), Representation.INT),
        )
        val opened = flow.join()
        val otherwise = flow.split(builder.call(program.typeTests.test(storage.type), MirType.I1, list))
        flow.write(iteration.modifications, heap.load(list, storage.modifications))
        flow.jump(opened)
        flow.enterFalse(otherwise)
        flow.write(iteration.position, constant(OTHER))
        flow.write(iteration.source, dispatch(call, list))
        flow.jump(opened)
        flow.place(opened)
        return iteration
    }

    private fun element(iteration: ListIteration): Int {
        val position = flow.read(iteration.position)
        val list = flow.read(iteration.source)
        val modifications = heap.load(list, storage.modifications)
        require(builder.compare(IntPredicate.EQ, modifications, flow.read(iteration.modifications)), "ConcurrentModificationException")
        val elements = heap.load(list, storage.elements)
        require(builder.compare(IntPredicate.ULT, position, heap.arrayLength(elements)), "ArrayIndexOutOfBoundsException")
        flow.write(iteration.position, builder.binary(MirOp.ADD, position, constant(1)))
        val type = ArrayType.Array
        val address = builder.index(builder.offset(elements, type.dataOffset, FieldTable.ELEMENTS), position, type.element.size)
        return heap.load(address, type.element, AliasGroup.elements(type.element.kind))
    }

    private inline fun choose(iteration: ListIteration, node: Int, representation: Representation, direct: () -> Int): Int {
        val result = flow.join(representation)
        val otherwise = flow.split(builder.compare(IntPredicate.SGE, flow.read(iteration.position), constant(0)))
        flow.jump(result, direct())
        flow.enterFalse(otherwise)
        flow.jump(result, dispatch(node, flow.read(iteration.source)))
        return flow.place(result)
    }

    private fun dispatch(node: Int, receiver: Int): Int {
        val callee = context.resolve(node)
        return flow.call(program.dispatch.selector(callee).index, program.signature(callee), intArrayOf(receiver))
    }

    private fun require(condition: Int, exception: String) {
        val holds = flow.join()
        val fails = flow.split(condition)
        flow.jump(holds)
        flow.enterFalse(fails)
        function.fail(exception)
        flow.place(holds)
    }

    private fun iterationOf(node: Int): ListIteration? {
        if (iterations.isEmpty()) return null
        val receiver = tree[node, Slot.ARGUMENTS]
        return if (tree.kind(receiver) == NodeKind.GET_VALUE) iterations[tree[receiver, Slot.SYMBOL]] else null
    }

    private fun constant(value: Long): Int = builder.const(MirType.I32, value)

    private companion object {
        const val OTHER = -1L
        val ITERATORS = listOf("Iterable", "Collection", "List").flatMapTo(HashSet()) { listOf("kotlin.collections/$it.iterator", "kotlin.collections/Mutable$it.iterator") }
        val TESTS = setOf("kotlin.collections/Iterator.hasNext", "kotlin.collections/MutableIterator.hasNext")
        val STEPS = setOf("kotlin.collections/Iterator.next", "kotlin.collections/MutableIterator.next")
    }
}
