package gg.sona.sora.lower

import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ArrayGeneration(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun generate(node: Int, type: ArrayType): Int {
        val (sizeNode, generatorNode) = context.children(node, Slot.ARGUMENTS)
        val size = function.lower(sizeNode, Representation.INT)
        if (!flow.isReachable) return Flow.NONE
        val lambda = function.inlining.lambda(generatorNode)
        val closure = if (lambda == null) function.lower(generatorNode, Representation.REFERENCE) else Flow.NONE
        if (!flow.isReachable) return Flow.NONE
        val array = flow.call(program.arrays.allocator(type), MirType.REF, size)
        fill(array, size, type) { index ->
            val value = lambda?.invoke(intArrayOf(function.coerce(index, Representation.INT, lambda.types.single()))) ?: call(closure, index)
            function.coerce(value, lambda?.result ?: Representation.REFERENCE, type.element)
        }
        return array
    }

    private inline fun fill(array: Int, size: Int, type: ArrayType, value: (Int) -> Int) {
        val done = flow.join()
        val guard = flow.split(builder.compare(IntPredicate.SGT, size, builder.const(MirType.I32, 0)))
        val counter = flow.declare(builder.const(MirType.I32, 0), Representation.INT)
        val loop = flow.openLoop()
        val index = flow.read(counter)
        val element = value(index)
        if (flow.isReachable) {
            val address = builder.index(builder.offset(array, type.dataOffset), index, type.element.size)
            heap.store(array, address, type.element, element, AliasGroup.elements(type.element.kind))
            val next = builder.binary(MirOp.ADD, index, builder.const(MirType.I32, 1))
            flow.write(counter, next)
            val exit = flow.split(builder.compare(IntPredicate.SLT, next, size))
            flow.closeLoop(loop)
            flow.enterFalse(exit)
            flow.jump(done)
        } else {
            flow.closeLoop(loop)
        }
        flow.enterFalse(guard)
        flow.jump(done)
        flow.place(done)
    }

    private fun call(closure: Int, index: Int): Int {
        val method = checkNotNull(program.resolver.functionNamed("kotlin/Function1.invoke"))
        val argument = function.coerce(index, Representation.INT, Representation.REFERENCE)
        return flow.call(program.dispatch.selector(method).index, MirType.REF, closure, argument)
    }
}
