package gg.sona.sora.lower

import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MemoryFlag

internal class ArcLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program

    fun lower(node: Int, callee: Declaration): Int? {
        if (callee.name != ADD) return null
        val (counter, change) = context.children(node, Slot.ARGUMENTS)
        val holder = function.lower(counter, Representation.REFERENCE)
        if (!context.flow.isReachable) return Flow.NONE
        val value = function.lower(change, Representation.INT)
        if (!context.flow.isReachable) return Flow.NONE
        val type = program.resolver.classNamed("kotlin.concurrent.atomics", "AtomicInt")
        val slot = program.shapes.of(type).slot(type.fields.single())
        return context.builder.atomicAdd(context.heap.address(holder, slot), value, MemoryFlag.RELAXED.mask)
    }

    private companion object {
        const val ADD = "gg.sona.sora/addReference"
    }
}
