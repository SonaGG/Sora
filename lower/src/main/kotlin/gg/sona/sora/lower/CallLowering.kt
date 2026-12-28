package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder

internal class CallLowering(
    private val program: ProgramLowering,
    private val function: FunctionLowering,
    private val source: SourceFile,
    private val builder: MirBuilder,
    private val flow: Flow,
) {
    private val intrinsics = IntrinsicLowering(builder, flow, program.runtime)
    private val builtins = BuiltinLowering(program, function, builder, flow)

    fun lower(tree: IrTree, node: Int): Int {
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        val name = source.name(symbol)
        val nodes = buildList { tree.forEachChild(node, Slot.ARGUMENTS, ::add) }
        if (name.startsWith(BUILTIN_PACKAGE)) {
            val value = builtins.lower(name.removePrefix(BUILTIN_PACKAGE), tree, nodes)
            return function.coerce(value, Representation.BOOLEAN, function.representation(node))
        }
        val callee = program.resolver.resolve(source, symbol)
        val signature = program.signature(callee)
        val arguments = arguments(tree, callee, nodes, signature) ?: return Flow.NONE
        val isVirtual = callee.isVirtual && tree[node, Slot.SUPER] == IrTree.NONE
        val value = if (isVirtual) invoke(program.dispatch.selector(callee).index, signature, arguments) else direct(callee, signature, arguments)
        return function.coerce(value, signature.result, function.representation(node))
    }

    fun intrinsic(kind: String, arguments: IntArray, signature: Signature): Int =
        intrinsics.lower(kind, arguments, signature.parameters.first(), signature.result)

    fun invoke(target: Int, signature: Signature, arguments: IntArray): Int {
        val value = builder.call(target, signature.result.type, *arguments)
        if (signature.result == Representation.NOTHING) {
            builder.unreachable()
            flow.stop()
        }
        return if (signature.result.isValue) value else Flow.NONE
    }

    fun concatenate(tree: IrTree, node: Int): Int {
        var result = Flow.NONE
        tree.forEachChild(node, Slot.ARGUMENTS) { argument ->
            val representation = function.representation(argument)
            val value = function.lower(argument, representation)
            if (!flow.isReachable) return Flow.NONE
            val text = text(value, representation)
            result = if (result == Flow.NONE) text else direct(program.known.concatenate, CONCATENATION, intArrayOf(result, text))
        }
        return if (result == Flow.NONE) builder.objectAddress(program.string("")) else result
    }

    private fun text(value: Int, representation: Representation): Int {
        if (representation == Representation.UNIT) return text(function.coerce(value, representation, REFERENCE), REFERENCE)
        if (representation != REFERENCE) return direct(program.known.toString(representation), Signature(listOf(representation), REFERENCE), intArrayOf(value))
        val result = flow.join(REFERENCE)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, builder.objectAddress(program.string("null")))
        flow.enterFalse(isNull)
        val selector = program.dispatch.selector(program.known.toString)
        flow.jump(result, invoke(selector.index, selector.signature, intArrayOf(value)))
        return flow.place(result)
    }

    private fun direct(callee: Declaration, signature: Signature, arguments: IntArray): Int {
        if (callee.isAbstract) throw UnsupportedFeatureException("Direct call to abstract ${callee.name}")
        val kind = Annotations.argument(callee, ProgramLowering.INTRINSIC_ANNOTATION)
        if (kind != null) return intrinsic(kind, arguments, signature)
        return invoke(program.function(callee), signature, arguments)
    }

    private fun arguments(tree: IrTree, callee: Declaration, nodes: List<Int>, signature: Signature): IntArray? {
        if (nodes.size != signature.parameters.size || nodes.any { tree.kind(it) == NodeKind.MISSING }) {
            throw UnsupportedFeatureException("Default argument in a call to ${callee.name}")
        }
        val values = IntArray(nodes.size)
        for (index in nodes.indices) {
            values[index] = function.lower(nodes[index], signature.parameters[index])
            if (!flow.isReachable) return null
        }
        return values
    }

    private companion object {
        const val BUILTIN_PACKAGE = "kotlin.internal.ir/"
        val REFERENCE = Representation.REFERENCE
        val CONCATENATION = Signature(listOf(REFERENCE, REFERENCE), REFERENCE)
    }
}
