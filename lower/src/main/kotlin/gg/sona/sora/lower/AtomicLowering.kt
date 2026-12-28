package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.IntPredicate

internal class AtomicLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val externals: ExternalLowering,
) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun lowerField(operation: AtomicOperation, node: Int): Int {
        val arguments = context.children(node, Slot.ARGUMENTS)
        val reference = arguments.first()
        if (tree.kind(reference) != NodeKind.RICH_PROPERTY_REFERENCE) throw UnsupportedFeatureException("Atomic access through a stored property reference")
        val property = program.resolver.resolve(context.scope, SymbolReference(tree[reference, Slot.REFLECTION_TARGET]))
        val field = property.members.first { it.kind == NodeKind.FIELD }
        val shape = if (field.field.isStatic) program.storages.of(field.source).shape else program.shapes.of(checkNotNull(field.owner))
        val holder = when {
            field.field.isStatic -> builder.objectAddress(program.storages.of(field.source).global)
            else -> function.lower(tree[reference, Slot.ARGUMENTS], Representation.REFERENCE)
        }
        val slot = shape.slot(field)
        val values = values(arguments.drop(1), slot.representation) ?: return Flow.NONE
        return finish(operation, holder, builder.offset(holder, slot.offset), slot.representation, slot.aliasGroup, values, node)
    }

    fun lowerElement(operation: AtomicOperation, node: Int): Int {
        val arguments = context.children(node, Slot.ARGUMENTS)
        val type = checkNotNull(ArrayType.of(program.types.className(context.source, tree[arguments.first(), Slot.TYPE]))) { "Unknown array type" }
        val array = function.lower(arguments[0], Representation.REFERENCE)
        val index = function.lower(arguments[1], Representation.INT)
        val values = values(arguments.drop(2), type.element) ?: return Flow.NONE
        val address = externals.elementAddress(type, array, index)
        return finish(operation, array, address, type.element, AliasGroup.elements(type.element.kind), values, node)
    }

    private fun values(nodes: List<Int>, representation: Representation): IntArray? {
        val values = IntArray(nodes.size) { function.lower(nodes[it], representation) }
        return values.takeIf { flow.isReachable }
    }

    private fun finish(
        operation: AtomicOperation,
        holder: Int,
        address: Int,
        representation: Representation,
        aliasGroup: Int,
        values: IntArray,
        node: Int,
    ): Int {
        if (representation.kind in UNSUPPORTED && operation >= AtomicOperation.COMPARE_AND_SET) {
            throw UnsupportedFeatureException("Atomic update of ${representation.kind}")
        }
        val result = when (operation) {
            AtomicOperation.GET -> heap.load(address, representation, aliasGroup, isVolatile = true)
            AtomicOperation.SET -> {
                heap.store(holder, address, representation, values[0], aliasGroup, isVolatile = true)
                return Flow.NONE
            }
            AtomicOperation.GET_AND_ADD -> builder.atomicAdd(address, values[0])
            AtomicOperation.GET_AND_SET -> decode(builder.atomicExchange(address, encode(values[0], representation)), holder, representation)
            AtomicOperation.COMPARE_AND_SET, AtomicOperation.COMPARE_AND_EXCHANGE -> {
                val expected = encode(values[0], representation)
                val previous = builder.compareExchange(address, expected, encode(values[1], representation))
                if (operation == AtomicOperation.COMPARE_AND_EXCHANGE) {
                    decode(previous, holder, representation)
                } else {
                    val succeeded = builder.compare(IntPredicate.EQ, previous, expected)
                    if (representation.isReference) heap.remember(holder)
                    return function.coerce(succeeded, Representation.BOOLEAN, function.representation(node))
                }
            }
        }
        return function.coerce(result, representation, function.representation(node))
    }

    private fun encode(value: Int, representation: Representation): Int = if (representation.isReference) builder.encode(value) else value

    private fun decode(value: Int, holder: Int, representation: Representation): Int {
        if (!representation.isReference) return value
        val reference = builder.decode(value)
        heap.remember(holder)
        return reference
    }

    private companion object {
        val UNSUPPORTED = setOf(ValueKind.BOOLEAN, ValueKind.FLOAT, ValueKind.DOUBLE)
    }
}
