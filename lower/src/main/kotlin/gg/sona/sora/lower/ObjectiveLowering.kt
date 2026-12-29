package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirType

internal class ObjectiveLowering(private val context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering) {
    private val program = context.program
    private val objective = program.objective
    private val builder = context.builder
    private val flow = context.flow
    private val objects = ObjectiveCalls(context)

    fun classPointer(type: Declaration): Int =
        if (objective.isSubclass(type)) flow.call(objective.classes.getter(type), MirType.PTR) else builder.call(objective.reference(type), MirType.PTR)

    fun classObject(type: Declaration): Int = objects.toManaged(classPointer(type))

    fun instantiate(type: Declaration): Int {
        classPointer(type)
        return objects.instantiate(builder.globalAddress(objective.classes.definition(type)))
    }

    fun pointer() {
        flow.start()
        function.returnValue(objects.emitPointer(builder.parameter(0)))
    }

    fun isInstance(type: Declaration) {
        flow.start()
        val value = builder.parameter(0)
        function.returnValue(
            when {
                ObjectiveNames.isOpaque(type.name) || objective.isMeta(type) -> builder.const(MirType.I1, 1)
                objective.isProtocol(type) -> objects.conforms(value, protocol(type))
                else -> objects.isKind(value, classPointer(type))
            },
        )
    }

    fun member(member: Declaration) {
        flow.start()
        val self = builder.parameter(0)
        val value = when (member) {
            program.known.equals -> objects.equals(self, builder.parameter(1))
            program.known.hashCode -> objects.hash(self)
            else -> objects.description(self)
        }
        function.returnValue(value)
    }

    fun registerClass(type: Declaration, definition: Int) {
        flow.start()
        val address = builder.globalAddress(definition)
        val registered = builder.load(MirType.PTR, address, Long.SIZE_BYTES, MemoryFlag.ACQUIRE.mask)
        val isMissing = flow.split(builder.compare(IntPredicate.EQ, registered, builder.nullRef(MirType.PTR)))
        val superclass = classPointer(checkNotNull(program.resolver.superclass(type)))
        val protocols = objective.classes.protocols(type)
        val frame = ForeignFrame(context)
        frame.open(usesStack = protocols.isNotEmpty(), usesScope = false)
        val list = if (protocols.isEmpty()) builder.nullRef(MirType.PTR) else frame.allocate(protocols.size.toLong() * Long.SIZE_BYTES)
        protocols.forEachIndexed { index, type -> builder.store(builder.offset(list, index * Long.SIZE_BYTES), protocol(type), Long.SIZE_BYTES) }
        val created = objects.register(address, superclass, list)
        frame.close()
        function.returnValue(created)
        flow.enterFalse(isMissing)
        function.returnValue(registered)
    }

    fun implement(target: Declaration, types: ForeignSignature, passing: ForeignPassing) = function.thunks.guarded {
        val signature = program.signature(target)
        ForeignConversions(context, function).receive(types, passing) { imported ->
            val arguments = IntArray(imported.size - 1) { position ->
                val index = if (position == 0) 0 else position + 1
                function.coerce(imported[index], types.parameters[index].managed, signature.parameters[position])
            }
            val value = calls.invoke(program.function(target), signature, arguments)
            if (types.result.managed == Representation.UNIT) Flow.NONE else function.coerce(value, signature.result, types.result.managed)
        }
    }

    fun initialize(constructor: Declaration, types: ForeignSignature, passing: ForeignPassing) = function.thunks.guarded {
        val signature = program.signature(constructor)
        ForeignConversions(context, function).receive(types, passing) { imported ->
            val arguments = IntArray(imported.size - 1) { position ->
                val index = if (position == 0) 0 else position + 1
                function.coerce(imported[index], types.parameters[index].managed, signature.parameters[position])
            }
            calls.invoke(program.function(constructor), signature, arguments)
            imported[0]
        }
    }

    fun invokeFunction(types: ForeignSignature, method: Declaration, passing: ForeignPassing) = function.thunks.guarded {
        val selector = program.dispatch.selector(method)
        ForeignConversions(context, function).receive(types, passing) { imported ->
            val target = objects.blockTarget(imported[0])
            val arguments = IntArray(imported.size) { index ->
                if (index == 0) target else function.coerce(imported[index], types.parameters[index].managed, Representation.REFERENCE)
            }
            val value = calls.invoke(selector.index, selector.signature, arguments)
            if (types.result.managed == Representation.UNIT) Flow.NONE else function.coerce(value, Representation.REFERENCE, types.result.managed)
        }
    }

    fun invokeBlock(block: ForeignSignature) {
        flow.start()
        val self = builder.parameter(0)
        val pointer = objects.loadPointer(self)
        val arguments = block.parameters.mapIndexed { index, type ->
            ForeignArgument(type, function.coerce(builder.parameter(index + 1), Representation.REFERENCE, type.managed), type.managed)
        }
        val invoke = builder.load(MirType.PTR, builder.offset(pointer, BLOCK_INVOKE_OFFSET), Long.SIZE_BYTES)
        val receiver = ForeignArgument(ForeignType.ADDRESS, pointer, Representation.POINTER)
        val value = ForeignConversions(context, function).call(listOf(receiver) + arguments, block.result) {
            builder.callForeign(invoke, it.result, *it.values)
        }
        if (flow.isReachable) builder.call(objective.keep, MirType.VOID, self)
        function.returnValue(function.coerce(value, block.result.managed, Representation.REFERENCE))
    }

    private fun protocol(type: Declaration): Int {
        val getter = objective.protocolGetter(type) ?: return objects.protocol(builder.globalAddress(objective.text(objective.protocolName(type))))
        return builder.call(program.foreignFunctions.of(getter, type.source.library, emptyList(), MirType.PTR), MirType.PTR)
    }

    private companion object {
        const val BLOCK_INVOKE_OFFSET = 16
    }
}
