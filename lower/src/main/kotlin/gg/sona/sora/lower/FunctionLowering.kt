package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SyntheticBodyKind
import gg.sona.sora.mir.MirType

internal class FunctionLowering(private val context: LoweringContext, private val result: Representation) {
    private val program = context.program
    private val source = context.source
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val tuples = context.heap.tuples
    val coercion = Coercion(context)
    val inlining = InlineLowering(context, this)
    private val calls = CallLowering(context, this)
    val closings = ClosingLowering(context, this, calls)
    val casts = CastLowering(context, this)
    val members = MemberLowering(context, this)
    private val construction = ConstructionLowering(context, this, calls)
    val references = ReferenceLowering(context, this, calls)
    val enums = EnumLowering(context, this, members)
    private val control = ControlLowering(context, this)
    private val tailCalls = TailCallLowering(context, this, calls, control)
    val thunks = ThunkLowering(context, this, calls)
    val objectives by lazy { ObjectiveLowering(context, this, calls) }
    val messages by lazy { ObjectiveCallLowering(context, this) }
    val initializers = InitializerLowering(context, this, calls, members)
    val lateness = LateInitialization(context, this)
    val locals = LocalTable(context, this, members)
    private val entry = EntryLowering(context, this, members)
    val annotations by lazy { AnnotationLowering(context, this, calls, members) }
    val threads by lazy { ThreadStorageLowering(context, this, calls) }
    val identities by lazy { IdentityLowering(context, this, calls, members) }
    val tests by lazy { TestLowering(context, this, calls, members) }
    private var own: Representation? = null
    private val returnsSelf: Boolean get() = own != null

    fun lowerBody(function: Declaration, signature: Signature) {
        context.container = function
        flow.start()
        if (program.types.owners.isBarrier(function)) hold(context.parameter(0))
        own = if (function.kind == NodeKind.CONSTRUCTOR) checkNotNull(function.owner).takeIf(program.types::isUnboxed)?.let(program.types::ofValueClass) else null
        if (function.kind == NodeKind.CONSTRUCTOR) entry.constructor(function, signature, returnsSelf) else entry.function(function, signature)
        lowerDeclared(function)
    }

    fun lowerClosure(function: Declaration, signature: Signature, shape: ClassShape, boundCount: Int) {
        context.container = function
        flow.start()
        val instance = context.parameter(0)
        for (slot in shape.own) bind(slot.key as Int, members.load(instance, slot), slot.representation)
        function.parameters.drop(boundCount).forEachIndexed { index, parameter ->
            locals.bind(function, parameter, context.parameter(index + 1), signature.parameters[index + 1])
        }
        lowerDeclared(function)
    }

    fun lowerIntrinsic(kind: String, signature: Signature) {
        flow.start()
        returnValue(calls.intrinsic(kind, IntArray(signature.parameters.size, context::parameter), signature))
    }

    fun lowerForeign(function: Declaration, signature: Signature) {
        flow.start()
        calls.foreignBody(function, signature)
    }

    fun lowerExternal(name: String, signature: Signature) {
        flow.start()
        returnValue(calls.external(name, IntArray(signature.parameters.size, context::parameter)))
    }

    fun lowerReplacement(value: (LoweringContext) -> Int) {
        flow.start()
        returnValue(value(context))
    }

    fun lowerDefaults(target: Declaration, isMissing: BooleanArray) {
        context.container = target
        flow.start()
        val signature = program.signature(target)
        val captures = program.capturesOf(target)
        val trailing = if (target.isSuspend) 1 else 0
        val first = signature.parameters.size - isMissing.size - trailing
        val arguments = IntArray(signature.parameters.size)
        repeat(first) { arguments[it] = context.parameter(it) }
        entry.captures(captures, first - captures.size)
        if (target[Slot.DISPATCH_RECEIVER] != IrTree.NONE) {
            val owner = if (target.kind == NodeKind.CONSTRUCTOR) target.owner?.owner else target.owner
            locals.enter(checkNotNull(owner), context.parameter(first), signature.parameters[first])
        }
        var provided = first
        target.parameters.forEachIndexed { index, parameter ->
            val representation = signature.parameters[index + first]
            val value = if (isMissing[index]) lower(context.initializer(target, parameter), representation) else context.parameter(provided++)
            if (!flow.isReachable) return
            arguments[index + first] = value
            locals.bind(target, parameter, value, representation)
        }
        if (target.isSuspend) arguments[arguments.lastIndex] = context.parameter(provided)
        val value = calls.invoke(calls.target(target), signature, arguments)
        if (flow.isReachable) returnValue(value)
    }

    fun enterInline(callee: Declaration, arguments: List<InlineArgument>) {
        context.declare(callee)
        for (argument in arguments) bind(callee, argument)
        entry.statics(callee)
    }

    fun bind(callee: Declaration, argument: InlineArgument) {
        val symbol = callee.tree[argument.parameter, Slot.SYMBOL]
        when {
            argument.lambda != null -> locals.bind(symbol, argument.lambda)
            argument.parameter == callee[Slot.DISPATCH_RECEIVER] ->
                locals.enter(checkNotNull(callee.owner), argument.value, argument.representation).also { bind(symbol, argument.value, argument.representation) }
            else -> locals.bind(callee, argument.parameter, argument.value, argument.representation)
        }
    }

    fun lowerInline(function: Declaration, result: Representation): Int {
        val join = control.openBlock(function[Slot.SYMBOL], result)
        lowerStatements(function)
        flow.jump(join)
        return flow.place(join)
    }

    fun lambda(node: Int): InlineLambda? = locals.lambda(node)

    fun lowerStatements(initializer: Declaration) {
        if (initializer[Slot.BODY] == IrTree.NONE) fail("UnsupportedOperationException")
        else closings.lowerStatements(initializer, context.statements(initializer))
    }

    fun representation(node: Int): Representation = program.types.representation(context.scope, tree[node, Slot.TYPE])

    fun coerce(value: Int, from: Representation, to: Representation): Int =
        when {
            !flow.isReachable -> Flow.NONE
            to == Representation.NOTHING || from == Representation.NOTHING && to.isValue -> fail("KotlinNothingValueException")
            else -> coercion.coerce(value, from, to)
        }

    fun fail(exception: String): Int {
        flow.fail(program.throwers.of(exception))
        return Flow.NONE
    }

    fun lower(node: Int, expected: Representation): Int {
        val value = lowerExpected(node, expected)
        if (value == Flow.NONE || expected != Representation.REFERENCE || !flow.isReachable) return value
        if (program.types.owners.contains(context.scope, tree[node, Slot.TYPE])) hold(value)
        return program.trusted.narrow(context, node, value)
    }

    private fun hold(value: Int) = builder.call(program.runtime.hold, MirType.VOID, value)

    private fun lowerExpected(node: Int, expected: Representation): Int = when {
        !flow.isReachable -> Flow.NONE
        tree.kind(node) == NodeKind.CALL -> context.at(node) { calls.lower(node, expected) }
        expected == Representation.REFERENCE && control.yieldsReference(node) -> control.lowerReference(node)
        !expected.isReference && context.unboxed.ofResult(node) == expected -> context.at(node) { control.lowerAs(node, expected) }
        else -> coerce(lower(node), representation(node), expected)
    }

    fun lowerResult(node: Int): Int = if (returnsSelf) lower(node, Representation.UNIT) else lower(node, result)

    fun returnValue(value: Int) {
        if (!flow.isReachable) return
        val returned = if (returnsSelf) coerce(locals.self, checkNotNull(own), result) else value
        if (returned == Flow.NONE) builder.ret() else builder.ret(tuples.send(returned))
        flow.stop()
    }

    fun finish() {
        if (!flow.isReachable) return
        when {
            returnsSelf -> returnValue(locals.self)
            result == Representation.UNIT -> builder.ret()
            result == Representation.REFERENCE -> builder.ret(builder.objectAddress(program.classes.unitObject))
            else -> builder.unreachable()
        }
        flow.stop()
    }

    fun bind(symbol: Int, value: Int, representation: Representation) = locals.bind(symbol, value, representation)

    fun enterInstance(instance: Int) {
        locals.self = instance
    }

    fun enterValue(value: Int) = locals.enter(checkNotNull(locals.type), value, checkNotNull(own))

    fun enumerationOf(type: Declaration, value: Int): Int = enums.ofValue(type, value)

    fun enumEntry(node: Int): Int = enums.address(node)

    fun concatenate(left: Int, right: Int): Int = calls.concatenate(left, right)

    fun captured(capture: Capture, lent: MutableList<Int>? = null): Int {
        val local = locals.find(capture.symbol, lent)
        if (local.isShared) return local.value
        return coerce(locals.value(local), local.representation, capture.representation)
    }

    fun lowerStatement(node: Int) {
        if (!flow.isReachable) return
        when (tree.kind(node)) {
            NodeKind.VARIABLE -> context.at(node) { locals.declareVariable(node) }
            NodeKind.FUNCTION, NodeKind.CLASS -> context.scope.declare(tree, node)
            NodeKind.LOCAL_DELEGATED_PROPERTY -> {
                context.scope.declare(tree, node)
                if (tree[node, Slot.DELEGATE_VARIABLE] != IrTree.NONE) locals.declareVariable(tree[node, Slot.DELEGATE_VARIABLE])
                for (slot in ACCESSORS) if (tree[node, slot] != IrTree.NONE) context.scope.declare(tree, tree[node, slot])
            }
            NodeKind.CALL -> context.at(node) { calls.lower(node, Representation.UNIT) }
            NodeKind.COMPOSITE -> tree.forEachChild(node, Slot.STATEMENTS, ::lowerStatement)
            else -> lower(node)
        }
    }

    private fun lower(node: Int): Int = if (flow.isReachable) context.at(node) { lowerReachable(node) } else Flow.NONE

    private fun lowerReachable(node: Int): Int =
        when (val kind = tree.kind(node)) {
            NodeKind.CONST -> constant(node)
            NodeKind.CALL -> calls.lower(node, representation(node))
            NodeKind.STRING_CONCATENATION -> calls.concatenate(node)
            NodeKind.GET_VALUE -> locals.read(node)
            NodeKind.SET_VALUE -> locals.write(node)
            NodeKind.GET_OBJECT -> if (representation(node) == Representation.UNIT) Flow.NONE else members.instance(node)
            NodeKind.GET_ENUM_VALUE -> enums.read(node)
            NodeKind.GET_FIELD -> members.get(node)
            NodeKind.SET_FIELD -> members.set(node)
            NodeKind.GET_CLASS -> references.classOf(node)
            NodeKind.CLASS_REFERENCE -> references.classReference(node)
            NodeKind.RICH_FUNCTION_REFERENCE -> references.functionReference(node)
            NodeKind.RICH_PROPERTY_REFERENCE -> references.propertyReference(node)
            NodeKind.CONSTRUCTOR_CALL -> construction.create(node)
            NodeKind.DELEGATING_CONSTRUCTOR_CALL, NodeKind.ENUM_CONSTRUCTOR_CALL -> construction.delegate(node, locals.self)
            NodeKind.INSTANCE_INITIALIZER_CALL -> initializeInstance()
            NodeKind.VARARG -> construction.literal(node)
            NodeKind.THROW -> raise(node)
            NodeKind.TYPE_OPERATOR -> casts.lower(node)
            NodeKind.BLOCK, NodeKind.COMPOSITE -> control.block(node)
            in CONTROL -> control.lower(node)
            else -> throw UnsupportedFeatureException("$kind in ${source.packageName.ifEmpty { "the root package" }}")
        }

    private fun lowerDeclared(function: Declaration) {
        context.declare(function)
        if (function[Slot.BODY] == IrTree.NONE) return lowerStatements(function)
        val body = context.statements(function)
        if (tree.kind(body) == NodeKind.SYNTHETIC_BODY) {
            enums.lowerGenerated(checkNotNull(function.owner), SyntheticBodyKind.entries[tree[body, Slot.SYNTHETIC_KIND]])
            return
        }
        if (function.kind == NodeKind.FUNCTION && function.function.isTailrec) return tailCalls.lower(function, body)
        closings.lowerStatements(function, body)
        finish()
    }

    private fun constant(node: Int): Int = when (ConstKind.entries[tree[node, Slot.CONST_KIND]]) {
        ConstKind.NULL -> builder.nullRef()
        ConstKind.STRING -> builder.objectAddress(program.string(source.string(tree[node, Slot.CONST_LOW])))
        else -> builder.const(representation(node).type, tree.long(node, Slot.CONST_LOW))
    }

    private fun raise(node: Int): Int {
        val exception = context.heap.outOfLine { lower(tree[node, Slot.VALUE], Representation.REFERENCE) }
        if (flow.isReachable) flow.fail(program.runtime.throwException, exception)
        return Flow.NONE
    }

    private fun initializeInstance(): Int {
        val owner = checkNotNull(locals.type)
        if (!returnsSelf) {
            members.initialize(owner, locals.self)
            return Flow.NONE
        }
        val values = owner.fields.map { members.initialValue(it, program.types.ofField(it)) ?: return Flow.NONE }
        if (!flow.isReachable) return Flow.NONE
        enterValue(tuples.join(values))
        owner.members.filter { it.kind == NodeKind.ANONYMOUS_INITIALIZER }.forEach(::lowerStatements)
        return Flow.NONE
    }

    private companion object {
        val ACCESSORS = intArrayOf(Slot.GETTER_FUNCTION, Slot.SETTER_FUNCTION)
        val CONTROL = setOf(
            NodeKind.RETURNABLE_BLOCK, NodeKind.WHEN, NodeKind.WHILE, NodeKind.DO_WHILE,
            NodeKind.BREAK, NodeKind.CONTINUE, NodeKind.RETURN, NodeKind.TRY, NodeKind.INLINED_FUNCTION_BLOCK,
        )
    }
}
