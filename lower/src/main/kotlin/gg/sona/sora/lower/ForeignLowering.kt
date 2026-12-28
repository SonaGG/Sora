package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirOp

internal class ForeignLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow

    fun lower(name: String, node: Int): Int? {
        LAYOUT_PROPERTIES[name]?.let { return layoutProperty(it, node) }
        if (name == TYPE_OF) return function.instanceOf(companion(argumentType(node, 0)))
        val intrinsic = Annotations.argument(context.resolve(node), ProgramLowering.INTRINSIC_ANNOTATION)
        return when (intrinsic) {
            "INTEROP_CONVERT" -> convert(node)
            "INTEROP_FUNPTR_INVOKE" -> invokePointer(node)
            "INTEROP_STATIC_C_FUNCTION" -> callback(node)
            else -> null
        }
    }

    private fun layoutProperty(select: (ForeignLayout) -> Long, node: Int): Int? {
        val receiver = tree[node, Slot.ARGUMENTS]
        if (tree.kind(receiver) != NodeKind.CALL || context.source.name(context.symbol(receiver)) != TYPE_OF) return null
        val layout = ForeignTypes.layout(argumentType(receiver, 0)) ?: return null
        val representation = function.representation(node)
        return builder.const(representation.type, select(layout))
    }

    private fun convert(node: Int): Int {
        val argument = tree[node, Slot.ARGUMENTS]
        val source = function.representation(argument)
        val value = function.lower(argument, source)
        if (!flow.isReachable) return Flow.NONE
        val target = function.representation(node)
        if (!target.isPrimitive || target.isNullable) throw UnsupportedFeatureException("Conversion to a type parameter")
        return when {
            source.size == target.size -> value
            source.size > target.size -> builder.convert(MirOp.TRUNC, value, target.type)
            source.isPlain -> builder.convert(MirOp.SEXT, value, target.type)
            else -> builder.convert(MirOp.ZEXT, value, target.type)
        }
    }

    private fun invokePointer(node: Int): Int {
        val nodes = context.children(node, Slot.ARGUMENTS)
        val pointer = function.lower(nodes[0], function.representation(nodes[0]))
        val arguments = IntArray(nodes.size - 1)
        for (index in arguments.indices) {
            val representation = ForeignValues.checked(program.types.representation(context.scope, typeArgument(node, index)))
            val value = function.lower(nodes[index + 1], representation)
            if (!flow.isReachable) return Flow.NONE
            arguments[index] = ForeignValues.export(builder, value, representation)
        }
        val result = ForeignValues.checked(program.types.representation(context.scope, typeArgument(node, arguments.size)))
        val value = flow.callIndirect(pointer, ForeignValues.stored(result).type, *arguments)
        return function.coerce(ForeignValues.import(builder, value, result), result, function.representation(node))
    }

    private fun callback(node: Int): Int {
        val reference = tree[node, Slot.ARGUMENTS]
        if (tree.kind(reference) != NodeKind.RICH_FUNCTION_REFERENCE || tree[reference, Slot.ARGUMENTS] != IrTree.NONE) {
            throw UnsupportedFeatureException("C function that is not a plain function reference")
        }
        val target = context.scope.declare(tree, tree[reference, Slot.INVOKE_FUNCTION])
        return builder.functionAddress(program.callbacks.of(target))
    }

    private fun companion(type: Declaration): Declaration =
        type.companion ?: throw UnsupportedFeatureException("C type without a companion object: ${type.name}")

    private fun argumentType(node: Int, index: Int): Declaration =
        program.types.erased(context.scope, typeArgument(node, index)).declaration ?: throw UnsupportedFeatureException("C type of a type parameter")

    private fun typeArgument(node: Int, index: Int): Int = tree.element(tree[node, Slot.TYPE_ARGUMENTS], index)

    private companion object {
        const val TYPE_OF = "kotlinx.cinterop/typeOf"
        val LAYOUT_PROPERTIES = mapOf(
            "kotlinx.cinterop/CVariable.Type.size.<get-size>" to ForeignLayout::size,
            "kotlinx.cinterop/CVariable.Type.align.<get-align>" to ForeignLayout::alignment,
        )
    }
}
