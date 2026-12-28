package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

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
        val target = target(arguments.first())
        val slot = target.slot
        val values = values(arguments.drop(1), slot.representation) ?: return Flow.NONE
        return finish(operation, target.holder, builder.offset(target.holder, slot.offset), slot.representation, slot.aliasGroup, values, node)
    }

    fun lowerElement(operation: AtomicOperation, node: Int): Int {
        val arguments = context.children(node, Slot.ARGUMENTS)
        val type = checkNotNull(ArrayType.of(program.types.className(context.scope, tree[arguments.first(), Slot.TYPE]))) { "Unknown array type" }
        val array = function.lower(arguments[0], Representation.REFERENCE)
        val index = function.lower(arguments[1], Representation.INT)
        val values = values(arguments.drop(2), type.element) ?: return Flow.NONE
        val address = externals.elementAddress(type, array, index)
        return finish(operation, array, address, type.element, AliasGroup.elements(type.element.kind), values, node)
    }

    private fun target(node: Int): FieldTarget {
        val expression = InlineLambda.returned(tree, node) ?: node
        if (tree.kind(expression) == NodeKind.RICH_PROPERTY_REFERENCE) return target(ReturnedReference(function, context, expression))
        val returned = if (tree.kind(expression) == NodeKind.CALL) function.inlining.lambdaCalled(expression)?.returnedReference() else null
        return target(returned ?: throw UnsupportedFeatureException("Atomic access through a stored property reference"))
    }

    private fun target(reference: ReturnedReference): FieldTarget {
        val tree = reference.context.tree
        val property = program.resolver.resolve(reference.context.scope, SymbolReference(tree[reference.node, Slot.REFLECTION_TARGET]))
        val field = property.members.first { it.kind == NodeKind.FIELD }
        if (field.field.isStatic) {
            val storage = program.storages.holding(field)
            return FieldTarget(builder.objectAddress(storage.global), storage.shape.slot(field))
        }
        val holder = reference.owner.lower(tree[reference.node, Slot.ARGUMENTS], Representation.REFERENCE)
        return FieldTarget(holder, program.shapes.of(checkNotNull(field.owner)).slot(field))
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

    private fun encode(value: Int, representation: Representation): Int = when (representation.kind) {
        ValueKind.REFERENCE -> builder.encode(value)
        ValueKind.BOOLEAN -> builder.convert(MirOp.ZEXT, value, MirType.I8)
        ValueKind.FLOAT -> builder.convert(MirOp.BITCAST, value, MirType.I32)
        ValueKind.DOUBLE -> builder.convert(MirOp.BITCAST, value, MirType.I64)
        else -> value
    }

    private fun decode(value: Int, holder: Int, representation: Representation): Int = when (representation.kind) {
        ValueKind.REFERENCE -> builder.decode(value).also { heap.remember(holder) }
        ValueKind.BOOLEAN -> builder.convert(MirOp.TRUNC, value, MirType.I1)
        ValueKind.FLOAT, ValueKind.DOUBLE -> builder.convert(MirOp.BITCAST, value, representation.type)
        else -> value
    }
}
