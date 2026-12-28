package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.VariableFlags
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class FunctionLowering(
    private val program: ProgramLowering,
    private val source: SourceFile,
    target: MirFunction,
    private val result: Representation,
) {
    private val tree = IrTree()
    private val builder = MirBuilder(target)
    private val heap = HeapEmitter(builder, program.runtime)
    private val flow = Flow(builder, heap)
    private val coercion = Coercion(program, builder, heap)
    private val calls = CallLowering(program, this, source, builder, flow)
    private val casts = CastLowering(program, this, source, builder, flow)
    private val members = MemberLowering(program, this, source, tree, builder, heap, flow)
    private val construction = ConstructionLowering(program, this, source, tree, builder, heap, flow, calls)
    private val control = ControlLowering(this, tree, flow)
    private val locals = HashMap<Int, Local>()
    private var type: Declaration? = null
    private var self = Flow.NONE

    fun lowerBody(function: Declaration, signature: Signature) {
        flow.start()
        val isConstructor = function.kind == NodeKind.CONSTRUCTOR
        val first = if (isConstructor) 1 else 0
        function.parameters.forEachIndexed { index, parameter ->
            val position = index + first
            locals[function.tree[parameter, Slot.SYMBOL]] = Local(builder.parameter(position), isMutable = false, signature.parameters[position])
        }
        if (isConstructor || function[Slot.DISPATCH_RECEIVER] != IrTree.NONE) enter(checkNotNull(function.owner), builder.parameter(0))
        if (isConstructor) program.storages.initializerOfCompanion(checkNotNull(type))?.let(members::ensure)
        if (isConstructor) program.shapes.of(checkNotNull(type)).outer?.let { members.store(self, it, builder.parameter(1)) }
        if (function.owner == null) program.storages.of(source).initializer?.let(members::ensure)
        val body = source.file.statementBody(function[Slot.BODY], function[Slot.START_OFFSET], IrDecoder(tree))
        if (tree.kind(body) != NodeKind.BLOCK_BODY) throw UnsupportedFeatureException("Generated body of ${function.name}")
        tree.forEachChild(body, Slot.STATEMENTS, ::lowerStatement)
        finish()
    }

    fun lowerIntrinsic(kind: String, signature: Signature) {
        flow.start()
        returnValue(calls.intrinsic(kind, IntArray(signature.parameters.size, builder::parameter), signature))
    }

    fun lowerBridge(callee: Int, signature: Signature, actual: Signature) {
        flow.start()
        val arguments = IntArray(signature.parameters.size) {
            coerce(builder.parameter(it), signature.parameters[it], actual.parameters[it])
        }
        val value = calls.invoke(callee, actual, arguments)
        if (flow.isReachable) returnValue(coerce(value, actual.result, signature.result))
    }

    fun lowerDefaults(target: Declaration, isMissing: BooleanArray) {
        flow.start()
        val signature = program.signature(target)
        val first = signature.parameters.size - isMissing.size
        val arguments = IntArray(signature.parameters.size)
        if (first == 1) arguments[0] = builder.parameter(0)
        if (target.kind != NodeKind.CONSTRUCTOR && target[Slot.DISPATCH_RECEIVER] != IrTree.NONE) enter(checkNotNull(target.owner), builder.parameter(0))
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
            locals[target.tree[parameter, Slot.SYMBOL]] = Local(value, isMutable = false, representation)
        }
        val value = calls.invoke(calls.target(target), signature, arguments)
        if (flow.isReachable) returnValue(value)
    }

    fun initializeFile(flag: Int, fields: List<Declaration>) {
        startInitializer(flag)
        val storage = program.storages.of(source)
        val holder = builder.objectAddress(storage.global)
        for (field in fields) if (flow.isReachable) members.initialize(holder, storage.shape.slot(field))
        finish()
    }

    fun initializeObject(flag: Int, instance: Int, constructor: Declaration) {
        startInitializer(flag)
        calls.invoke(program.function(constructor), program.signature(constructor), intArrayOf(builder.objectAddress(instance)))
        finish()
    }

    fun lowerStatements(initializer: Declaration) {
        val body = source.file.statementBody(initializer[Slot.BODY], initializer[Slot.START_OFFSET], IrDecoder(tree))
        tree.forEachChild(body, Slot.STATEMENTS, ::lowerStatement)
    }

    fun representation(node: Int): Representation = program.types.representation(source, tree[node, Slot.TYPE])

    fun coerce(value: Int, from: Representation, to: Representation): Int =
        if (flow.isReachable) coercion.coerce(value, from, to) else Flow.NONE

    fun lower(node: Int, expected: Representation): Int = coerce(lower(node), representation(node), expected)

    fun returnValue(value: Int) {
        if (!flow.isReachable) return
        if (value == Flow.NONE) builder.ret() else builder.ret(value)
        flow.stop()
    }

    fun returnFrom(node: Int) = returnValue(lower(node, result))

    fun lowerStatement(node: Int) {
        if (!flow.isReachable) return
        when (tree.kind(node)) {
            NodeKind.VARIABLE -> declare(node)
            NodeKind.FUNCTION, NodeKind.CLASS, NodeKind.LOCAL_DELEGATED_PROPERTY -> throw UnsupportedFeatureException("Local ${tree.kind(node)}")
            else -> lower(node)
        }
    }

    private fun lower(node: Int): Int {
        if (!flow.isReachable) return Flow.NONE
        return when (val kind = tree.kind(node)) {
            NodeKind.CONST -> constant(node)
            NodeKind.CALL -> calls.lower(tree, node)
            NodeKind.STRING_CONCATENATION -> calls.concatenate(tree, node)
            NodeKind.GET_VALUE -> read(node)
            NodeKind.SET_VALUE -> write(node)
            NodeKind.GET_OBJECT -> if (representation(node) == Representation.UNIT) Flow.NONE else members.instance(node)
            NodeKind.GET_FIELD -> members.get(node)
            NodeKind.SET_FIELD -> members.set(node)
            NodeKind.CONSTRUCTOR_CALL -> construction.create(node)
            NodeKind.DELEGATING_CONSTRUCTOR_CALL -> construction.delegate(node, self)
            NodeKind.INSTANCE_INITIALIZER_CALL -> initializeInstance()
            NodeKind.THROW -> construction.fail(node)
            NodeKind.TYPE_OPERATOR -> casts.lower(tree, node)
            NodeKind.BLOCK, NodeKind.COMPOSITE, NodeKind.INLINED_FUNCTION_BLOCK -> control.block(node)
            NodeKind.RETURNABLE_BLOCK, NodeKind.WHEN, NodeKind.WHILE, NodeKind.DO_WHILE, NodeKind.BREAK, NodeKind.CONTINUE, NodeKind.RETURN ->
                control.lower(node)
            else -> throw UnsupportedFeatureException("$kind in ${source.packageName.ifEmpty { "the root package" }}")
        }
    }

    private fun constant(node: Int): Int = when (ConstKind.entries[tree[node, Slot.CONST_KIND]]) {
        ConstKind.NULL -> builder.nullRef()
        ConstKind.STRING -> builder.objectAddress(program.string(source.string(tree[node, Slot.CONST_LOW])))
        else -> builder.const(representation(node).type, tree.long(node, Slot.CONST_LOW))
    }

    private fun declare(node: Int) {
        val representation = representation(node)
        val initial = tree[node, Slot.INITIAL_VALUE]
        val value = if (initial == IrTree.NONE) Flow.NONE else lower(initial, representation)
        if (!flow.isReachable) return
        val isMutable = VariableFlags(tree[node, Slot.FLAGS]).isVar || initial == IrTree.NONE
        val storage = if (isMutable) flow.declare(value, representation) else value
        locals[tree[node, Slot.SYMBOL]] = Local(storage, isMutable, representation)
    }

    private fun initializeInstance(): Int {
        members.initialize(checkNotNull(type), self)
        return Flow.NONE
    }

    private fun enter(owner: Declaration, instance: Int) {
        type = owner
        self = instance
        locals.putIfAbsent(receiver(owner), Local(instance, isMutable = false, Representation.REFERENCE))
    }

    private fun startInitializer(flag: Int) {
        flow.start()
        builder.store(builder.globalAddress(flag), builder.const(MirType.I8, 1), 1)
    }

    private fun receiver(owner: Declaration): Int = owner.tree[owner[Slot.THIS_RECEIVER], Slot.SYMBOL]

    private fun local(node: Int): Local = tree[node, Slot.SYMBOL].let { symbol ->
        locals[symbol] ?: enclosing(symbol) ?: throw UnsupportedFeatureException("Captured variable")
    }

    private fun enclosing(symbol: Int): Local? {
        var owner = type
        var instance = self
        while (owner != null) {
            val outer = program.shapes.of(owner).outer ?: return null
            instance = members.load(instance, outer)
            owner = owner.owner
            if (owner != null && receiver(owner) == symbol) return Local(instance, isMutable = false, Representation.REFERENCE)
        }
        return null
    }

    private fun read(node: Int): Int {
        val local = local(node)
        return coerce(if (local.isMutable) flow.read(local.value) else local.value, local.representation, representation(node))
    }

    private fun write(node: Int): Int {
        val local = local(node)
        val value = lower(tree[node, Slot.VALUE], local.representation)
        if (flow.isReachable) flow.write(local.value, value)
        return Flow.NONE
    }

    private fun finish() {
        if (!flow.isReachable) return
        if (result == Representation.UNIT) builder.ret() else builder.unreachable()
        flow.stop()
    }
}
