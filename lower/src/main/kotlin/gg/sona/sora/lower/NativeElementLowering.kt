package gg.sona.sora.lower

import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirType

internal class NativeElementLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val builder = context.builder
    private val heap = context.heap

    fun lower(node: Int, callee: Declaration): Int? {
        if (callee.name !in OPERATIONS) return null
        val argument = context.tree.element(context.tree[node, Slot.TYPE_ARGUMENTS], 0)
        val element = context.program.types.representation(context.scope, argument)
        if (!element.isValue || element.leaves.any(Representation::isReference)) throw ForbiddenElementException(context.program.types.className(context.scope, argument) ?: "an unknown type")
        val type = context.program.flat.of(element)
        if (callee.name == SIZE) return builder.const(MirType.I32, type.size.toLong())
        val parameters = listOf(Representation.REFERENCE, Representation.LONG, Representation.INT, element)
        val values = context.children(node, Slot.ARGUMENTS).mapIndexed { index, argument ->
            function.lower(argument, parameters[index]).also { if (!context.flow.isReachable) return Flow.NONE }
        }
        val address = builder.index(builder.toPointer(values[1]), values[2], type.size)
        if (callee.name == READ) return heap.tuples.join(type.parts.map { heap.load(builder.offset(address, it.offset), it.representation, AliasGroup.NATIVE) })
        val parts = heap.tuples.parts(values[3])
        type.parts.forEachIndexed { index, part -> heap.initialize(builder.offset(address, part.offset), part.representation, parts[index], AliasGroup.NATIVE) }
        return Flow.NONE
    }

    private companion object {
        const val SIZE = "gg.sona.sora/sizeOfNativeElement"
        const val READ = "gg.sona.sora/readNativeElement"
        val OPERATIONS = setOf(SIZE, READ, "gg.sona.sora/writeNativeElement")
    }
}
