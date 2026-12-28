package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SyntheticBodyKind
import gg.sona.sora.klib.VariableFlags
import gg.sona.sora.mir.MirType

internal class FunctionLowering(private val context: LoweringContext, private val result: Representation) {
    private val program = context.program
    private val source = context.source
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val coercion = Coercion(context)
    val inlining = InlineLowering(context, this)
    private val calls = CallLowering(context, this)
    private val casts = CastLowering(context, this)
    private val members = MemberLowering(context, this)
    private val construction = ConstructionLowering(context, this, calls)
    val references = ReferenceLowering(context, this, calls)
    private val enums = EnumLowering(context, this, members)
    private val control = ControlLowering(context, this)
    val thunks = ThunkLowering(context, this, calls)
    val initializers = InitializerLowering(context, this, calls, members)
    private val locals = LocalTable(context, members)
    private var returnsSelf = false

    fun lowerBody(function: Declaration, signature: Signature) {
        flow.start()
        if (function.kind == NodeKind.CONSTRUCTOR) enterConstructor(function, signature) else enterFunction(function, signature)
        lowerDeclared(function)
    }

    fun lowerClosure(function: Declaration, signature: Signature, shape: ClassShape, boundCount: Int) {
        flow.start()
        val instance = builder.parameter(0)
        for (slot in shape.own) bind(slot.key as Int, members.load(instance, slot), slot.representation)
        function.parameters.drop(boundCount).forEachIndexed { index, parameter ->
            bind(function.tree[parameter, Slot.SYMBOL], builder.parameter(index + 1), signature.parameters[index + 1])
        }
        lowerDeclared(function)
    }

    fun lowerIntrinsic(kind: String, signature: Signature) {
        flow.start()
        returnValue(calls.intrinsic(kind, IntArray(signature.parameters.size, builder::parameter), signature))
    }

    fun lowerExternal(name: String, signature: Signature) {
        flow.start()
        returnValue(calls.external(name, IntArray(signature.parameters.size, builder::parameter)))
    }

    fun lowerDefaults(target: Declaration, isMissing: BooleanArray) {
        flow.start()
        val signature = program.signature(target)
        val captures = program.capturesOf(target)
        val first = signature.parameters.size - isMissing.size
        val arguments = IntArray(signature.parameters.size)
        repeat(first) { arguments[it] = builder.parameter(it) }
        bindCaptures(captures, first - captures.size)
        val hasReceiver = target.kind != NodeKind.CONSTRUCTOR && target[Slot.DISPATCH_RECEIVER] != IrTree.NONE
        if (hasReceiver) locals.enter(checkNotNull(target.owner), builder.parameter(first), signature.parameters[first])
        var provided = first
        target.parameters.forEachIndexed { index, parameter ->
            val representation = signature.parameters[index + first]
            val value = if (isMissing[index]) {
                val body = target.tree[parameter, Slot.INITIALIZER]
                lower(source.file.expressionBody(body, target.tree[parameter, Slot.START_OFFSET], IrDecoder(tree)), representation)
            } else {
                builder.parameter(provided++)
            }
            if (!flow.isReachable) return
            arguments[index + first] = value
            bind(target.tree[parameter, Slot.SYMBOL], value, representation)
        }
        val value = calls.invoke(calls.target(target), signature, arguments)
        if (flow.isReachable) returnValue(value)
    }

    fun enterInline(callee: Declaration, arguments: List<InlineArgument>) {
        for (argument in arguments) bind(callee, argument)
        if (callee.owner == null) program.storages.of(source).initializer?.let(members::ensure)
    }

    fun bind(callee: Declaration, argument: InlineArgument) {
        val symbol = callee.tree[argument.parameter, Slot.SYMBOL]
        when {
            argument.lambda != null -> locals.bind(symbol, argument.lambda)
            argument.parameter == callee[Slot.DISPATCH_RECEIVER] ->
                locals.enter(checkNotNull(callee.owner), argument.value, argument.representation).also { bind(symbol, argument.value, argument.representation) }
            else -> bind(symbol, argument.value, argument.representation)
        }
    }

    fun lowerInline(function: Declaration, result: Representation): Int {
        val join = control.openBlock(function[Slot.SYMBOL], result)
        lowerStatements(function)
        flow.jump(join)
        return flow.place(join)
    }

    fun defaultValue(callee: Declaration, parameter: Int): Int =
        source.file.expressionBody(callee.tree[parameter, Slot.INITIALIZER], callee.tree[parameter, Slot.START_OFFSET], IrDecoder(tree))

    fun lambda(node: Int): InlineLambda? = locals.lambda(node)

    fun lowerStatements(initializer: Declaration) {
        val body = source.file.statementBody(initializer[Slot.BODY], initializer[Slot.START_OFFSET], IrDecoder(tree))
        tree.forEachChild(body, Slot.STATEMENTS, ::lowerStatement)
    }

    fun representation(node: Int): Representation = program.types.representation(context.scope, tree[node, Slot.TYPE])

    fun coerce(value: Int, from: Representation, to: Representation): Int =
        if (flow.isReachable) coercion.coerce(value, from, to) else Flow.NONE

    fun lower(node: Int, expected: Representation): Int = coerce(lower(node), representation(node), expected)

    fun lowerResult(node: Int): Int = if (returnsSelf) lower(node, Representation.UNIT) else lower(node, result)

    fun returnValue(value: Int) {
        if (!flow.isReachable) return
        val returned = if (returnsSelf) locals.self else value
        if (returned == Flow.NONE) builder.ret() else builder.ret(returned)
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

    fun enterValue(value: Int) = locals.enter(checkNotNull(locals.type), value, result)

    fun enumEntry(node: Int): Int = enums.address(node)

    fun concatenate(left: Int, right: Int): Int = calls.concatenate(left, right)

    fun captured(capture: Capture): Int {
        val local = locals.find(capture.symbol)
        return coerce(locals.value(local), local.representation, capture.representation)
    }

    fun lowerStatement(node: Int) {
        if (!flow.isReachable) return
        when (tree.kind(node)) {
            NodeKind.VARIABLE -> declare(node)
            NodeKind.FUNCTION, NodeKind.CLASS -> context.scope.declare(tree, node)
            NodeKind.LOCAL_DELEGATED_PROPERTY -> {
                declare(tree[node, Slot.DELEGATE_VARIABLE])
                for (slot in ACCESSORS) if (tree[node, slot] != IrTree.NONE) context.scope.declare(tree, tree[node, slot])
            }
            else -> lower(node)
        }
    }

    private fun lower(node: Int): Int {
        if (!flow.isReachable) return Flow.NONE
        return when (val kind = tree.kind(node)) {
            NodeKind.CONST -> constant(node)
            NodeKind.CALL -> calls.lower(node)
            NodeKind.STRING_CONCATENATION -> calls.concatenate(node)
            NodeKind.GET_VALUE -> read(node)
            NodeKind.SET_VALUE -> write(node)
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
            NodeKind.BLOCK, NodeKind.COMPOSITE, NodeKind.INLINED_FUNCTION_BLOCK -> control.block(node)
            in CONTROL -> control.lower(node)
            else -> throw UnsupportedFeatureException("$kind in ${source.packageName.ifEmpty { "the root package" }}")
        }
    }

    private fun enterConstructor(function: Declaration, signature: Signature) {
        val owner = checkNotNull(function.owner)
        returnsSelf = program.types.isUnboxed(owner)
        locals.type = owner
        val captures = program.capturesOf(function)
        val first = if (returnsSelf) 0 else 1 + captures.size
        bindParameters(function, signature, first)
        if (returnsSelf) return
        locals.enter(owner, builder.parameter(0), Representation.REFERENCE)
        bindCaptures(captures, first = 1)
        val shape = program.shapes.of(owner)
        captures.forEachIndexed { index, capture -> members.store(locals.self, shape.slot(capture.symbol), builder.parameter(index + 1)) }
        if (owner.classFlags.kind != ClassKind.ENUM_CLASS) program.storages.initializerOfCompanion(owner)?.let(members::ensure)
        shape.outer?.let { members.store(locals.self, it, builder.parameter(first)) }
    }

    private fun enterFunction(function: Declaration, signature: Signature) {
        val captures = program.capturesOf(function)
        bindCaptures(captures, first = 0)
        bindParameters(function, signature, captures.size)
        if (function[Slot.DISPATCH_RECEIVER] != IrTree.NONE) {
            locals.enter(checkNotNull(function.owner), builder.parameter(captures.size), signature.parameters[captures.size])
        }
        if (function.owner == null && !function.isLocal) program.storages.of(source).initializer?.let(members::ensure)
    }

    private fun lowerDeclared(function: Declaration) {
        val body = source.file.statementBody(function[Slot.BODY], function[Slot.START_OFFSET], IrDecoder(tree))
        if (tree.kind(body) == NodeKind.SYNTHETIC_BODY) {
            enums.lowerGenerated(checkNotNull(function.owner), SyntheticBodyKind.entries[tree[body, Slot.SYNTHETIC_KIND]])
            return
        }
        tree.forEachChild(body, Slot.STATEMENTS, ::lowerStatement)
        finish()
    }

    private fun bindParameters(function: Declaration, signature: Signature, first: Int) {
        function.parameters.forEachIndexed { index, parameter ->
            bind(function.tree[parameter, Slot.SYMBOL], builder.parameter(index + first), signature.parameters[index + first])
        }
    }

    private fun bindCaptures(captures: List<Capture>, first: Int) {
        captures.forEachIndexed { index, capture -> bind(capture.symbol, builder.parameter(index + first), capture.representation) }
    }

    private fun constant(node: Int): Int = when (ConstKind.entries[tree[node, Slot.CONST_KIND]]) {
        ConstKind.NULL -> builder.nullRef()
        ConstKind.STRING -> builder.objectAddress(program.string(source.string(tree[node, Slot.CONST_LOW])))
        else -> builder.const(representation(node).type, tree.long(node, Slot.CONST_LOW))
    }

    private fun raise(node: Int): Int {
        val exception = lower(tree[node, Slot.VALUE], Representation.REFERENCE)
        if (flow.isReachable) flow.fail(program.runtime.throwException, exception)
        return Flow.NONE
    }

    private fun declare(node: Int) {
        val representation = representation(node)
        val initial = tree[node, Slot.INITIAL_VALUE]
        val value = if (initial == IrTree.NONE) Flow.NONE else lower(initial, representation)
        if (!flow.isReachable) return
        val isMutable = VariableFlags(tree[node, Slot.FLAGS]).isVar || initial == IrTree.NONE
        val storage = if (isMutable) flow.declare(value, representation) else value
        locals.declare(tree[node, Slot.SYMBOL], Local(storage, isMutable, representation))
    }

    private fun initializeInstance(): Int {
        val owner = checkNotNull(locals.type)
        if (!returnsSelf) {
            members.initialize(owner, locals.self)
            return Flow.NONE
        }
        val field = owner.fields.single()
        val value = members.initialValue(field, program.types.ofField(field)) ?: return Flow.NONE
        enterValue(value)
        owner.members.filter { it.kind == NodeKind.ANONYMOUS_INITIALIZER }.forEach(::lowerStatements)
        return Flow.NONE
    }

    private fun read(node: Int): Int {
        val local = locals.find(tree[node, Slot.SYMBOL])
        return coerce(locals.value(local), local.representation, representation(node))
    }

    private fun write(node: Int): Int {
        val local = locals.find(tree[node, Slot.SYMBOL])
        val value = lower(tree[node, Slot.VALUE], local.representation)
        if (flow.isReachable) flow.write(local.value, value)
        return Flow.NONE
    }

    private companion object {
        val ACCESSORS = intArrayOf(Slot.GETTER_FUNCTION, Slot.SETTER_FUNCTION)
        val CONTROL = setOf(
            NodeKind.RETURNABLE_BLOCK, NodeKind.WHEN, NodeKind.WHILE, NodeKind.DO_WHILE,
            NodeKind.BREAK, NodeKind.CONTINUE, NodeKind.RETURN, NodeKind.TRY,
        )
    }
}
