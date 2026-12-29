package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirType

internal class ObjectiveCallLowering(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val objective = program.objective
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val objects = ObjectiveCalls(context)
    private val conversions = ForeignConversions(context, function)
    private val passed = ForeignArguments(context, function, text = ForeignKind.OBJECT)

    fun lower(node: Int, callee: Declaration, message: ObjectiveMessage): Int {
        val receiver = tree[node, Slot.ARGUMENTS]
        val objectClass = classReceiver(receiver)
        val value = if (objectClass == null) function.lower(receiver, Representation.REFERENCE) else builder.call(objective.reference(objectClass), MirType.PTR)
        if (!flow.isReachable) return Flow.NONE
        val arguments = passed.lower(node, callee, first = 1) ?: return Flow.NONE
        val result = program.foreignTypes.ofResult(callee)
        val superclass = tree[node, Slot.SUPER].takeIf { it != IrTree.NONE }
        val returned = when {
            superclass != null -> {
                val type = objective.external(program.resolver.resolve(context.scope, SymbolReference(superclass)))
                sendToSuper(message.selector, value, type, arguments, result, isVariadic(callee))
            }
            else -> send(message.selector, target(message, value, objectClass != null), arguments, result, isVariadic(callee))
        }
        return function.coerce(returned, result.managed, function.representation(node))
    }

    fun lowerBody(callee: Declaration, message: ObjectiveMessage, signature: Signature) {
        if (isVariadic(callee)) throw UnsupportedFeatureException("Reference to a variadic Objective-C method")
        val arguments = callee.parameters.drop(1).mapIndexed { index, parameter ->
            ForeignArgument(program.foreignTypes.ofParameter(callee, parameter), builder.parameter(index + 1), signature.parameters[index + 1])
        }
        val result = program.foreignTypes.ofResult(callee)
        val value = send(message.selector, target(message, builder.parameter(0), isPointer = false), arguments, result, isVariadic = false)
        function.returnValue(function.coerce(value, result.managed, signature.result))
    }

    fun construct(node: Int, constructor: Declaration): Int {
        val type = checkNotNull(constructor.owner)
        val arguments = passed.lower(node, constructor) ?: return Flow.NONE
        val instance = objects.allocate(builder.call(objective.reference(type), MirType.PTR))
        val result = ForeignType(ForeignKind.OBJECT, Representation.POINTER, type, acceptsNull = false, isOwned = true)
        return send(initializer(constructor), address(instance), arguments, result, isVariadic = false)
    }

    fun delegate(node: Int, constructor: Declaration, self: Int): Int {
        val type = checkNotNull(constructor.owner)
        val arguments = passed.lower(node, constructor) ?: return Flow.NONE
        val result = sendToSuper(initializer(constructor), self, type, arguments, ForeignType.ADDRESS, isVariadic = false)
        val isMissing = flow.split(builder.compare(IntPredicate.EQ, result, builder.nullRef(MirType.PTR)))
        function.fail("RuntimeException")
        flow.enterFalse(isMissing)
        val done = flow.join()
        val isSame = flow.split(builder.compare(IntPredicate.EQ, result, objects.pointer(self)))
        objects.release(result)
        flow.jump(done)
        flow.enterFalse(isSame)
        objects.release(result)
        function.fail("UnsupportedOperationException")
        flow.place(done)
        return Flow.NONE
    }

    private fun target(message: ObjectiveMessage, value: Int, isPointer: Boolean): ForeignArgument {
        if (message.isFactory) return address(objects.allocate(if (isPointer) value else objects.pointer(value)))
        if (isPointer) return address(value)
        val type = if (message.consumesReceiver) ForeignType.CONSUMED_RECEIVER else ForeignType.RECEIVER
        return ForeignArgument(type, value, Representation.REFERENCE)
    }

    private fun sendToSuper(selector: String, self: Int, type: Declaration, arguments: List<ForeignArgument>, result: ForeignType, isVariadic: Boolean): Int {
        val frame = ForeignFrame(context)
        frame.open(usesStack = true, usesScope = false)
        val target = frame.allocate(2L * Long.SIZE_BYTES)
        builder.store(target, objects.pointer(self), Long.SIZE_BYTES)
        builder.store(builder.offset(target, Long.SIZE_BYTES), builder.call(objective.reference(type), MirType.PTR), Long.SIZE_BYTES)
        val value = send(selector, address(target), arguments, result, isVariadic, SEND_TO_SUPER)
        if (flow.isReachable) builder.call(objective.keep, MirType.VOID, self)
        frame.close()
        return value
    }

    private fun send(
        selector: String,
        receiver: ForeignArgument,
        arguments: List<ForeignArgument>,
        result: ForeignType,
        isVariadic: Boolean,
        messenger: String = SEND,
    ): Int {
        val command = address(builder.call(objective.selector(selector), MirType.PTR))
        return conversions.call(listOf(receiver, command) + arguments, result) {
            val isIndirect = it.hasTarget && program.abi == ForeignAbi.SYSTEM_V_X64
            val target = builder.call(objective.messenger(if (isIndirect) messenger + INDIRECT else messenger), MirType.PTR)
            if (isVariadic) builder.callVariadic(target, it.fixedCount, it.result, *it.values)
            else builder.callForeign(target, it.result, *it.values)
        }
    }

    private fun address(pointer: Int) = ForeignArgument(ForeignType.ADDRESS, pointer, Representation.POINTER)

    private fun isVariadic(callee: Declaration): Boolean = callee.parameters.any { callee.tree[it, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE }

    private fun initializer(constructor: Declaration): String =
        Annotations.texts(constructor, ObjectiveNames.CONSTRUCTOR)?.firstOrNull() ?: throw UnsupportedFeatureException("Constructor of ${constructor.owner?.name}")

    private fun classReceiver(node: Int): Declaration? {
        var receiver = node
        while (tree.kind(receiver) == NodeKind.TYPE_OPERATOR && tree[receiver, Slot.OPERATOR] == TypeOperator.IMPLICIT_CAST.ordinal) {
            receiver = tree[receiver, Slot.VALUE]
        }
        if (tree.kind(receiver) != NodeKind.GET_OBJECT) return null
        return context.resolve(receiver).takeIf(objective::isClassObject)?.owner
    }

    private companion object {
        const val SEND = "objc_msgSend"
        const val SEND_TO_SUPER = "objc_msgSendSuper"
        const val INDIRECT = "_stret"
    }
}
