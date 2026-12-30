package gg.sona.sora.lower

import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirType

internal class FlatLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun lower(node: Int, callee: Declaration): Int? {
        val operation = OPERATIONS[callee.name] ?: return null
        val arrays = program.resolver.classNamed(PACKAGE, "FlatArray")
        val element = program.types.representation(context.scope, tree.element(tree[node, Slot.TYPE_ARGUMENTS], 0))
        val type = program.flat.of(if (element.isValue) element else Representation.REFERENCE)
        val arguments = context.children(node, Slot.ARGUMENTS)
        val values = IntArray(arguments.size) { index ->
            function.lower(arguments[index], operation.parameter(index, type.element)).also { if (!flow.isReachable) return Flow.NONE }
        }
        return when (operation) {
            FlatOperation.CREATE -> flow.call(program.flat.allocator(type, arrays), MirType.REF, values.single())
            FlatOperation.SIZE -> heap.arrayLength(values.single())
            FlatOperation.GET -> {
                requireElement(values, type, arrays)
                heap.tuples.join(type.parts.map { heap.load(address(values, type, it), it.representation, group(it)) })
            }
            FlatOperation.SET -> {
                requireElement(values, type, arrays)
                store(values, type)
                Flow.NONE
            }
            FlatOperation.COPY -> call("sora_copy_flat_elements", operation, values)
            FlatOperation.CLEAR -> {
                if (type.parts.any { it.representation.isReference }) call("sora_clear_flat_elements", operation, values) else Flow.NONE
            }
        }
    }

    private fun call(symbol: String, operation: FlatOperation, values: IntArray): Int {
        flow.call(program.external(symbol, operation.signature), MirType.VOID, *values)
        return Flow.NONE
    }

    private fun store(values: IntArray, type: FlatType) {
        val addresses = type.parts.map { address(values, type, it) }
        val references = addresses.filterIndexed { index, _ -> type.parts[index].representation.isReference }
        if (references.isNotEmpty()) heap.rememberElements(values[0], references)
        val parts = heap.tuples.parts(values[2])
        type.parts.forEachIndexed { index, part -> heap.initialize(addresses[index], part.representation, parts[index], group(part)) }
    }

    private fun address(values: IntArray, type: FlatType, part: FlatPart): Int =
        builder.index(builder.offset(values[0], type.dataOffset + part.offset, FieldTable.ELEMENTS), values[1], type.size)

    private fun group(part: FlatPart): Int = AliasGroup.elements(part.representation.kind)

    private fun requireElement(values: IntArray, type: FlatType, arrays: Declaration) {
        val [array, index] = values
        val expected = builder.globalAddress(program.flat.classOf(type, arrays).typeInfo)
        require(builder.compare(IntPredicate.EQ, heap.typeInfo(array), expected), "ClassCastException")
        require(builder.compare(IntPredicate.ULT, index, heap.arrayLength(array)), "ArrayIndexOutOfBoundsException")
    }

    private fun require(condition: Int, exception: String) {
        val isMet = flow.split(condition)
        val met = flow.join()
        flow.jump(met)
        flow.enterFalse(isMet)
        flow.fail(program.throwers.of(exception))
        flow.place(met)
    }

    private companion object {
        const val PACKAGE = "gg.sona.sora"
        val OPERATIONS = FlatOperation.entries.associateBy { "$PACKAGE/${it.function}" }
    }
}
