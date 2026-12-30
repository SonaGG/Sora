package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ConstructionLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val calls: CallLowering,
) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow
    private val generation = ArrayGeneration(context, function)

    fun create(node: Int): Int {
        val isOwning = context.takeOwning()
        val constructor = context.resolve(node)
        val type = checkNotNull(constructor.owner)
        if (program.objective.isExternal(type)) return function.messages.construct(node, constructor)
        val array = ArrayType.of(type.name)
        if (array != null && constructor.parameters.size > 1) return generation.generate(node, array)
        val arguments = calls.arguments(node, constructor) ?: return Flow.NONE
        if (array != null) return createArray(array, arguments.values.single())
        if (program.types.isUnboxed(type)) {
            return function.coerce(calls.constructValue(arguments), arguments.signature.result, function.representation(node))
        }
        val info = program.classes.of(type)
        val instance = if (info.layout.isForeign) function.objectives.instantiate(type) else heap.allocate(info.typeInfo, info.layout, isOwning || program.manual?.isOwned(type) == true)
        calls.construct(arguments, instance)
        return instance
    }

    fun delegate(node: Int, self: Int): Int {
        val constructor = context.resolve(node)
        if (constructor.name == ANY_CONSTRUCTOR || constructor.name == ENUM_CONSTRUCTOR) {
            function.closings.construct(context.container, constructor)
            return Flow.NONE
        }
        if (program.objective.isExternal(checkNotNull(constructor.owner))) return function.messages.delegate(node, constructor, self)
        val arguments = calls.arguments(node, constructor) ?: return Flow.NONE
        if (ListStorage.startsEmpty(context.container) && ListStorage.isBuiltBy(constructor)) arguments.values[0] = builder.const(MirType.I32, 0)
        if (program.types.isUnboxed(checkNotNull(constructor.owner))) enterValue(arguments)
        else calls.construct(arguments, self)
        function.closings.construct(context.container, constructor)
        return Flow.NONE
    }

    private fun createArray(type: ArrayType, size: Int): Int {
        val allocator = program.arrays.allocator(type)
        if (type != ArrayType.Array || !ListStorage.isBuiltBy(context.container)) return flow.call(allocator, MirType.REF, size)
        return ListStorage(builder, flow).allocate(allocator, program.arrays.empty(type), size)
    }

    private fun enterValue(arguments: CallArguments) {
        val value = calls.constructValue(arguments)
        val own = program.types.ofValueClass(checkNotNull(arguments.callee.owner))
        function.enterValue(function.coerce(value, arguments.signature.result, own))
    }

    fun literal(node: Int): Int {
        val type = checkNotNull(ArrayType.ofVararg(program.types.className(context.scope, tree[node, Slot.TYPE]))) { "Unknown array type" }
        val nodes = context.children(node, Slot.ELEMENTS)
        val hasSpread = nodes.any { tree.kind(it) == NodeKind.SPREAD }
        if (!hasSpread && type.element.isReference && nodes.size > MOST_HELD) return fillStepwise(type, nodes)
        val values = IntArray(nodes.size) { index ->
            val element = nodes[index]
            val isSpread = tree.kind(element) == NodeKind.SPREAD
            val value = if (isSpread) elements(tree[element, Slot.VALUE]) else function.lower(element, type.element)
            if (!flow.isReachable) return Flow.NONE
            value
        }
        return if (hasSpread) spread(type, nodes, values) else fill(type, values)
    }

    private fun elements(node: Int): Int = function.lower(node, function.representation(node))

    private fun fillStepwise(type: ArrayType, nodes: List<Int>): Int {
        val array = flow.call(program.arrays.allocator(type), MirType.REF, builder.const(MirType.I32, nodes.size.toLong()))
        nodes.forEachIndexed { index, node ->
            val value = function.lower(node, type.element)
            if (!flow.isReachable) return Flow.NONE
            heap.storeElement(array, element(array, type, index), type, value)
        }
        return array
    }

    private fun element(array: Int, type: ArrayType, index: Int): Int =
        builder.offset(array, type.dataOffset + index * type.element.size, FieldTable.ELEMENTS)

    private fun fill(type: ArrayType, values: IntArray): Int {
        if (values.isEmpty()) return builder.objectAddress(program.arrays.empty(type))
        val array = builder.call(program.arrays.allocator(type), MirType.REF, builder.const(MirType.I32, values.size.toLong()))
        values.forEachIndexed { index, value ->
            heap.initialize(element(array, type, index), type.element, value, AliasGroup.elements(type.element.kind))
        }
        return array
    }

    private fun spread(type: ArrayType, nodes: List<Int>, values: IntArray): Int {
        val isSpread = BooleanArray(nodes.size) { tree.kind(nodes[it]) == NodeKind.SPREAD }
        var size = builder.const(MirType.I32, isSpread.count { !it }.toLong())
        for (index in values.indices) if (isSpread[index]) size = add(size, heap.arrayLength(values[index]))
        val array = flow.call(program.arrays.allocator(type), MirType.REF, size)
        var position = builder.const(MirType.I32, 0)
        for ((index, value) in values.withIndex()) {
            if (isSpread[index]) {
                builder.call(program.runtime.copyElements, MirType.VOID, value, array, position)
                position = add(position, heap.arrayLength(value))
            } else {
                val address = builder.index(builder.offset(array, type.dataOffset, FieldTable.ELEMENTS), position, type.element.size)
                heap.storeElement(array, address, type, value)
                position = add(position, builder.const(MirType.I32, 1))
            }
        }
        return array
    }

    private fun add(left: Int, right: Int): Int = builder.binary(MirOp.ADD, left, right)

    private companion object {
        const val MOST_HELD = 16
        const val ANY_CONSTRUCTOR = "kotlin/Any.<init>"
        const val ENUM_CONSTRUCTOR = "kotlin/Enum.<init>"
    }
}
