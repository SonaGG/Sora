package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ForeignLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val conversions = ForeignConversions(context, function)

    fun lower(name: String, node: Int): Int? {
        LAYOUT_PROPERTIES[name]?.let { return layoutProperty(it, node) }
        if (name == TYPE_OF) return function.members.instanceOf(companion(argumentType(node, 0)))
        val intrinsic = Annotations.argument(context.resolve(node), ProgramLowering.INTRINSIC_ANNOTATION)
        return when (intrinsic) {
            "INTEROP_CONVERT", "INTEROP_NARROW", "INTEROP_SIGN_EXTEND" -> convert(node)
            "INTEROP_READ_BITS" -> BitFieldLowering(context, function).read(node)
            "INTEROP_WRITE_BITS" -> BitFieldLowering(context, function).write(node)
            "INTEROP_FUNPTR_INVOKE" -> invokePointer(node)
            "INTEROP_STATIC_C_FUNCTION" -> callback(node)
            "OBJC_GET_SELECTOR" -> selector(node)
            "OBJC_GET_OBJC_CLASS" -> function.objectives.classPointer(argumentType(node, 0))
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
        val types = program.foreignTypes
        val arguments = List(nodes.size - 1) { index ->
            val type = types.of(context.scope, typeArgument(node, index))
            val value = function.lower(nodes[index + 1], type.managed)
            if (!flow.isReachable) return Flow.NONE
            ForeignArgument(type, value, type.managed)
        }
        val result = types.of(context.scope, typeArgument(node, arguments.size))
        val value = conversions.call(arguments, result) { builder.callForeign(pointer, it.result, *it.values) }
        return function.coerce(value, result.managed, function.representation(node))
    }

    private fun callback(node: Int): Int {
        val reference = tree[node, Slot.ARGUMENTS]
        if (tree.kind(reference) != NodeKind.RICH_FUNCTION_REFERENCE || tree[reference, Slot.ARGUMENTS] != IrTree.NONE) {
            throw UnsupportedFeatureException("C function that is not a plain function reference")
        }
        val target = context.scope.declare(tree, tree[reference, Slot.INVOKE_FUNCTION])
        return builder.functionAddress(program.callbacks.of(target))
    }

    private fun selector(node: Int): Int {
        val name = ConstantValue.of(context.source, tree, tree[node, Slot.ARGUMENTS])?.takeIf { it.kind == ConstKind.STRING }
            ?: throw UnsupportedFeatureException("Selector that is not constant")
        return builder.call(program.objective.selector(context.source.string(name.bits.toInt())), MirType.PTR)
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
