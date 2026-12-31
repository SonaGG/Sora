package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.SyntheticBodyKind
import gg.sona.sora.lower.manual.ManualLowering
import gg.sona.sora.lower.manual.ManualStorage
import gg.sona.sora.lower.ownership.ir.Closer
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirType

internal class CallLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val intrinsics = IntrinsicLowering(context)
    private val builtins = BuiltinLowering(context, function)
    private val externals = ExternalLowering(program, builder, context.heap, flow)
    private val inlining = function.inlining
    private val suspending = SuspendLowering(context, function, this)
    private val foreign = ForeignLowering(context, function)
    private val foreignCalls = ForeignCallLowering(context, function)
    private val foreignMembers = ForeignMemberLowering(context, function)
    private val folding = ConstantFolding(context, function)
    private val atomics = AtomicLowering(context, function, externals)
    private val ranges = RangeLowering(context, function)
    private val flat = FlatLowering(context, function)
    private val arcs = ArcLowering(context, function)
    private val manual = ManualLowering(context, function)
    private val nativeElements = NativeElementLowering(context, function)

    fun lower(node: Int, expected: Representation): Int = lowerCall(node, expected).also { function.closings.refill(node) }

    private fun lowerCall(node: Int, expected: Representation): Int {
        val own = function.representation(node)
        val name = context.source.name(context.symbol(node))
        builtin(name, node, expected)?.let { return function.coerce(it, own, expected) }
        function.lists.next(name, node)?.let { value ->
            val callee = context.resolve(node)
            return function.casts.refine(value, REFERENCE, { program.bounds.of(callee.scope, callee[Slot.TYPE], callee) }, node, expected)
        }
        val callee = if (name == SuspendLowering.COMMON_SUSPEND) program.coroutines.suspendUnintercepted else context.resolve(node)
        special(node, callee)?.let { return function.coerce(it, own, expected) }
        function.closings.replaced(node)?.let { return function.members.setByAccessor(node, callee, it) }
        if (inlining.accepts(node, callee)) return inlining.lower(node, callee, expected)
        val arguments = arguments(node, callee, program.manual) ?: return Flow.NONE
        if (callee.isSuspend) arguments.values[arguments.values.lastIndex] = suspending.suspend()
        val value = when {
            arguments.defaults != null -> invoke(arguments.defaults, arguments.signature, arguments.values)
            tree[node, Slot.SUPER] != IrTree.NONE -> callSuper(SymbolReference(tree[node, Slot.SUPER]), arguments)
            callee.isVirtual -> invoke(program.dispatch.selector(callee).index, arguments.signature, arguments.values)
            else -> direct(callee, arguments.signature, arguments.values)
        }
        if (flow.isReachable) for (lambda in arguments.lent) context.heap.reclaim(lambda)
        if (callee.isSuspend) return if (flow.isReachable) function.coerce(suspending.resume(value, node), own, expected) else Flow.NONE
        val result = arguments.signature.result
        val isIntrinsic = Annotations.argument(callee, ProgramLowering.INTRINSIC_ANNOTATION) != null
        if (isIntrinsic) return function.coerce(function.coerce(value, result, own), own, expected)
        val refined = function.casts.refine(value, result, { program.bounds.of(callee.scope, callee[Slot.TYPE], callee) }, node, expected)
        if (flow.isReachable && expected != REFERENCE) function.thunks.free(value, result, own)
        return refined
    }

    fun isBuiltin(node: Int): Boolean = context.source.name(context.symbol(node)).let {
        it.startsWith(BUILTIN_PACKAGE) || it in SuspendLowering.INTRINSICS || it == SuspendLowering.COMMON_SUSPEND
    }

    private fun builtin(name: String, node: Int, expected: Representation): Int? {
        if (name.startsWith(BUILTIN_PACKAGE)) return builtins.lower(name.removePrefix(BUILTIN_PACKAGE), node)
        if (name in SuspendLowering.INTRINSICS) return suspending.lower(name, node, expected)
        if (name.startsWith(ForeignTypes.PACKAGE)) foreign.lower(name, node)?.let { return it }
        ranges.contains(name, node)?.let { return it }
        function.lists.hasNext(name, node)?.let { return it }
        function.lateness.isInitialized(name, node)?.let { return it }
        if (name == ASSERT && !program.checksAssertions) return Flow.NONE
        return if (name in ASSERTION_SWITCHES) builder.const(MirType.I1, if (program.checksAssertions) 1 else 0) else null
    }

    private fun special(node: Int, callee: Declaration): Int? {
        if (callee.name == TYPE_OF) {
            return builder.objectAddress(program.reflection.of(context.scope, tree.element(tree[node, Slot.TYPE_ARGUMENTS], 0), context.container))
        }
        ObjectiveMessage.of(callee)?.let { return function.messages.lower(node, callee, it) }
        foreignSymbol(callee)?.let { return foreignCalls.lower(node, callee, it) }
        val intrinsic = Annotations.argument(callee, ProgramLowering.INTRINSIC_ANNOTATION)
        AtomicOperation.onField(intrinsic)?.let { return atomics.lowerField(it, node) }
        AtomicOperation.onElement(intrinsic)?.let { return atomics.lowerElement(it, node) }
        if (intrinsic == WorkerLowering.INTRINSIC) return WorkerLowering(context, function, this).execute(node)
        if (intrinsic == BlobLowering.INTRINSIC) return BlobLowering(context).lower(node, callee)
        flat.lower(node, callee)?.let { return it }
        arcs.lower(node, callee)?.let { return it }
        manual.lower(node, callee)?.let { return it }
        nativeElements.lower(node, callee)?.let { return it }
        folding.lower(node, callee)?.let { return it }
        if (callee.isSynthetic) inlining.lambdaCalled(node)?.let { return inlining.invoke(node, it) }
        return ENUM_OPERATIONS[intrinsic]?.let { enumOperation(it, node) }
    }

    private fun foreignSymbol(callee: Declaration): String? = if (callee.kind == NodeKind.FUNCTION) ForeignTypes.symbolOf(callee) else null

    private fun enumOperation(kind: SyntheticBodyKind, node: Int): Int {
        val argument = tree.element(tree[node, Slot.TYPE_ARGUMENTS], 0)
        val type = program.types.erased(context.scope, argument).declaration ?: throw UnsupportedFeatureException("Enum operation on a type parameter")
        val name = if (kind == SyntheticBodyKind.ENUM_VALUEOF) function.lower(tree[node, Slot.ARGUMENTS], REFERENCE) else Flow.NONE
        return if (flow.isReachable) function.enums.lower(type, kind, name) else Flow.NONE
    }

    fun construct(arguments: CallArguments, self: Int) {
        invoke(arguments.defaults ?: program.function(arguments.callee), arguments.signature, intArrayOf(self, *arguments.values))
    }

    fun constructValue(arguments: CallArguments): Int =
        invoke(arguments.defaults ?: program.function(arguments.callee), arguments.signature, arguments.values)

    fun arguments(node: Int, callee: Declaration, manual: ManualStorage? = null): CallArguments? {
        val nodes = context.children(node, Slot.ARGUMENTS)
        val isMissing = BooleanArray(callee.parameters.size) { it >= nodes.size || tree.kind(nodes[it]) == NodeKind.MISSING }
        val omitted = Array(isMissing.size) { if (isMissing[it]) omittedVararg(callee, callee.parameters[it]) else null }
        for (index in omitted.indices) if (omitted[index] != null) isMissing[index] = false
        val target = if (isMissing.any { it }) program.resolver.withDefaults(context.scope, context.symbol(node), callee, isMissing) else callee
        val full = program.signature(target)
        val trailing = if (target.isSuspend) 1 else 0
        val skipped = full.parameters.size - isMissing.size - trailing
        val captured = program.capturesOf(target)
        val values = IntArray(captured.size + isMissing.count { !it } + trailing)
        captured.forEachIndexed { index, capture -> values[index] = function.captured(capture) }
        var count = captured.size
        val lent = ArrayList<Int>()
        val passed = PassedValues(function.closings, node)
        for (index in isMissing.indices) {
            if (isMissing[index]) continue
            val vararg = omitted[index]
            val isLent = manual != null && vararg == null && tree.kind(nodes[index]) == NodeKind.RICH_FUNCTION_REFERENCE && manual.lends(callee, callee.parameters[index])
            context.isOwning = isLent || manual != null && manual.gives(callee, callee.parameters[index])
            if (isLent) context.lent = lent
            values[count++] = if (vararg != null) builder.objectAddress(program.arrays.empty(vararg))
            else passed.lower(nodes[index], full.parameters[index + skipped]) { function.lower(nodes[index], full.parameters[index + skipped]) }
            context.isOwning = false
            context.lent = null
            if (!flow.isReachable) return null.also { passed.finish() }
            if (isLent) lent += values[count - 1]
        }
        passed.finish()
        if (count == captured.size + isMissing.size) return CallArguments(target, full, null, values, lent)
        val signature = Signature(full.parameters.filterIndexed { index, _ -> index < skipped || isMissing.getOrNull(index - skipped) != true }, full.result)
        return CallArguments(target, signature, program.defaults(target, isMissing, signature), values, lent)
    }

    fun target(callee: Declaration): Int = if (callee.isVirtual) program.dispatch.selector(callee).index else program.function(callee)

    fun foreignBody(callee: Declaration, signature: Signature) {
        ObjectiveMessage.of(callee)?.let { return function.messages.lowerBody(callee, it, signature) }
        val symbol = ForeignTypes.symbolOf(callee)
        if (symbol != null) return foreignCalls.lowerBody(callee, symbol, signature)
        val member = checkNotNull(ForeignMember.of(callee, program.resolver))
        val arguments = IntArray(signature.parameters.size, context::parameter)
        function.returnValue(foreignMembers.lower(callee, member, arguments))
    }

    fun intrinsic(kind: String, arguments: IntArray, signature: Signature): Int = intrinsics.lower(kind, arguments, signature)

    fun external(name: String, arguments: IntArray): Int = externals.lower(name, arguments)

    fun invoke(target: Int, signature: Signature, arguments: IntArray): Int {
        val value = flow.call(target, signature, arguments)
        if (signature.result == Representation.NOTHING) {
            builder.unreachable()
            flow.stop()
        }
        return if (signature.result.isValue) value else Flow.NONE
    }

    fun concatenate(node: Int): Int {
        var result = Flow.NONE
        var constant = ""
        fun append(text: Int) {
            result = if (result == Flow.NONE) text else concatenate(result, text)
        }
        fun appendConstant() {
            if (constant.isNotEmpty()) append(builder.objectAddress(program.string(constant)))
            constant = ""
        }
        tree.forEachChild(node, Slot.ARGUMENTS) { argument ->
            folding.text(argument)?.let {
                constant += it
                return@forEachChild
            }
            appendConstant()
            val representation = function.representation(argument)
            val value = function.lower(argument, representation)
            if (!flow.isReachable) return Flow.NONE
            append(text(value, representation, program.types.className(context.scope, tree[argument, Slot.TYPE]) == "kotlin/String"))
        }
        appendConstant()
        return if (result == Flow.NONE) builder.objectAddress(program.string("")) else result
    }

    fun concatenate(left: Int, right: Int): Int = direct(program.known.concatenate, CONCATENATION, intArrayOf(left, right))

    fun text(value: Int, representation: Representation, isString: Boolean = false): Int {
        if (!representation.isPrimitive || representation.isNullable) {
            return textOfReference(function.coerce(value, representation, REFERENCE), isString)
        }
        val callee = program.known.toString(representation) ?: return textOfReference(function.coerce(value, representation, REFERENCE), false)
        return direct(callee, Signature(listOf(representation), REFERENCE), intArrayOf(value))
    }

    private fun textOfReference(value: Int, isString: Boolean): Int {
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
        Annotations.argument(callee, ProgramLowering.INTRINSIC_ANNOTATION)?.let { return intrinsic(it, arguments, signature) }
        ForeignMember.of(callee, program.resolver)?.let { return foreignMembers.lower(callee, it, arguments) }
        val external = Annotations.argument(callee, ProgramLowering.EXTERNAL_ANNOTATION)
        if (external != null && ExternalLowering.isInline(external)) return external(external, arguments)
        return invoke(program.function(callee), signature, arguments)
    }

    fun omittedVararg(callee: Declaration, parameter: Int): ArrayType? {
        val isPlainVararg = callee.tree[parameter, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE && callee.tree[parameter, Slot.INITIALIZER] == IrTree.NONE
        return if (isPlainVararg) ArrayType.ofVararg(program.types.className(callee.scope, callee.tree[parameter, Slot.TYPE])) else null
    }

    fun close(closer: Closer, value: Int, representation: Representation) {
        val callee = closer.function
        val signature = program.signature(callee)
        val receiver = function.coerce(value, representation, signature.parameters.first())
        if (!flow.isReachable) return
        when {
            closer.isExact -> exact(callee, signature, intArrayOf(receiver))
            callee.isVirtual -> invoke(program.dispatch.selector(callee).index, signature, intArrayOf(receiver))
            else -> direct(callee, signature, intArrayOf(receiver))
        }
    }

    private fun callSuper(qualifier: SymbolReference, arguments: CallArguments): Int {
        val superclass = program.resolver.resolve(context.scope, qualifier)
        val target = program.resolver.implementation(superclass, arguments.callee) ?: arguments.callee
        if (target === arguments.callee) return exact(target, arguments.signature, arguments.values)
        return body(target, arguments.signature, arguments.values) ?: invoke(program.bridge(target, arguments.signature), arguments.signature, arguments.values)
    }

    private fun exact(target: Declaration, signature: Signature, arguments: IntArray): Int = body(target, signature, arguments) ?: direct(target, signature, arguments)

    private fun body(target: Declaration, signature: Signature, arguments: IntArray): Int? =
        program.manualFunctions.bodyOf(target)?.let { invoke(program.adapt(it, program.signature(target), signature, target, emptyList()), signature, arguments) }

    private companion object {
        const val ASSERT = "kotlin/assert"
        val ENUM_OPERATIONS = mapOf(
            "ENUM_VALUES" to SyntheticBodyKind.ENUM_VALUES,
            "ENUM_ENTRIES" to SyntheticBodyKind.ENUM_ENTRIES,
            "ENUM_VALUE_OF" to SyntheticBodyKind.ENUM_VALUEOF,
        )
        const val TYPE_OF = "kotlin.reflect/typeOf"
        const val BUILTIN_PACKAGE = "kotlin.internal.ir/"
        val ASSERTION_SWITCHES = setOf("kotlin/isAssertionThrowingErrorEnabled", "kotlin/isAssertionArgumentEvaluationEnabled")
        val REFERENCE = Representation.REFERENCE
        val CONCATENATION = Signature(listOf(REFERENCE, REFERENCE), REFERENCE)
    }
}
