package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.FloatPredicate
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
            if (name == NOT_NULL) return function.coerce(builtins.requireNotNull(nodes[0]), REFERENCE, function.representation(node))
            val value = builtins.lower(name.removePrefix(BUILTIN_PACKAGE), tree, nodes)
            return function.coerce(value, Representation.BOOLEAN, function.representation(node))
        }
        val callee = program.resolver.resolve(source, symbol)
        val arguments = arguments(tree, node, callee) ?: return Flow.NONE
        val value = when {
            arguments.defaults != null -> invoke(arguments.defaults, arguments.signature, arguments.values)
            tree[node, Slot.SUPER] != IrTree.NONE -> callSuper(SymbolReference(tree[node, Slot.SUPER]), arguments)
            callee.isVirtual -> invoke(program.dispatch.selector(callee).index, arguments.signature, arguments.values)
            else -> direct(callee, arguments.signature, arguments.values)
        }
        return function.coerce(value, arguments.signature.result, function.representation(node))
    }

    fun construct(arguments: CallArguments, self: Int) {
        val target = arguments.defaults ?: program.function(arguments.callee)
        invoke(target, arguments.signature, intArrayOf(self, *arguments.values))
    }

    fun arguments(tree: IrTree, node: Int, callee: Declaration): CallArguments? {
        val nodes = buildList { tree.forEachChild(node, Slot.ARGUMENTS, ::add) }
        val isMissing = BooleanArray(callee.parameters.size) { it >= nodes.size || tree.kind(nodes[it]) == NodeKind.MISSING }
        val target = if (isMissing.any { it }) program.resolver.withDefaults(callee, isMissing) else callee
        val full = program.signature(target)
        val skipped = full.parameters.size - isMissing.size
        val values = IntArray(isMissing.count { !it })
        var count = 0
        for (index in isMissing.indices) {
            if (isMissing[index]) continue
            values[count++] = function.lower(nodes[index], full.parameters[index + skipped])
            if (!flow.isReachable) return null
        }
        if (count == isMissing.size) return CallArguments(target, full, null, values)
        val signature = Signature(full.parameters.filterIndexed { index, _ -> index < skipped || !isMissing[index - skipped] }, full.result)
        return CallArguments(target, signature, program.defaults(target, isMissing, signature), values)
    }

    fun target(callee: Declaration): Int = if (callee.isVirtual) program.dispatch.selector(callee).index else program.function(callee)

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
            val isString = program.types.className(source, tree[argument, Slot.TYPE]) == "kotlin/String"
            val text = text(value, representation, isString)
            result = if (result == Flow.NONE) text else direct(program.known.concatenate, CONCATENATION, intArrayOf(result, text))
        }
        return if (result == Flow.NONE) builder.objectAddress(program.string("")) else result
    }

    private fun text(value: Int, representation: Representation, isString: Boolean = false): Int {
        if (representation == Representation.UNIT) return text(function.coerce(value, representation, REFERENCE), REFERENCE)
        if (representation != REFERENCE) return direct(program.known.toString(representation), Signature(listOf(representation), REFERENCE), intArrayOf(value))
        val result = flow.join(REFERENCE)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, builder.objectAddress(program.string("null")))
        flow.enterFalse(isNull)
        if (isString) {
            flow.jump(result, value)
            return flow.place(result)
        }
        val selector = program.dispatch.selector(program.known.toString)
        flow.jump(result, invoke(selector.index, selector.signature, intArrayOf(value)))
        return flow.place(result)
    }

    private fun direct(callee: Declaration, signature: Signature, arguments: IntArray): Int {
        if (callee.isAbstract) throw UnsupportedFeatureException("Direct call to abstract ${callee.name}")
        val kind = Annotations.argument(callee, ProgramLowering.INTRINSIC_ANNOTATION)
        if (kind != null) return intrinsic(kind, arguments, signature)
        if (Annotations.argument(callee, ProgramLowering.EXTERNAL_ANNOTATION) in NAN_TESTS) {
            return builder.compare(FloatPredicate.UNE, arguments[0], arguments[0])
        }
        return invoke(program.function(callee), signature, arguments)
    }

    private fun callSuper(qualifier: SymbolReference, arguments: CallArguments): Int {
        val superclass = program.resolver.resolve(source, qualifier)
        val target = program.resolver.implementation(superclass, arguments.callee) ?: arguments.callee
        if (target === arguments.callee) return direct(target, arguments.signature, arguments.values)
        return invoke(program.bridge(target, arguments.signature), arguments.signature, arguments.values)
    }

    private companion object {
        const val BUILTIN_PACKAGE = "kotlin.internal.ir/"
        const val NOT_NULL = "kotlin.internal.ir/CHECK_NOT_NULL"
        val NAN_TESTS = setOf("Kotlin_Double_isNaN", "Kotlin_Float_isNaN")
        val REFERENCE = Representation.REFERENCE
        val CONCATENATION = Signature(listOf(REFERENCE, REFERENCE), REFERENCE)
    }
}
