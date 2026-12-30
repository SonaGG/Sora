package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ThunkLowering(private val context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun bridge(callee: Int, signature: Signature, actual: Signature, guards: List<Guard>) {
        flow.start()
        for (guard in guards) check(guard, signature.result)
        val arguments = IntArray(signature.parameters.size) {
            function.coerce(context.parameter(it), signature.parameters[it], actual.parameters[it])
        }
        if (guards.isEmpty()) for (index in arguments.indices) free(context.parameter(index), signature.parameters[index], actual.parameters[index])
        val value = calls.invoke(callee, actual, arguments)
        if (!flow.isReachable) return
        val result = function.coerce(value, actual.result, signature.result)
        free(value, actual.result, signature.result)
        function.returnValue(result)
    }

    fun free(box: Int, from: Representation, to: Representation) {
        if (program.passedBoxes.isUnboxing(from, to)) builder.call(program.runtime.reclaim, MirType.VOID, box)
    }

    fun box(representation: Representation, isOwned: Boolean) {
        flow.start()
        function.returnValue(function.coercion.create(context.parameter(0), representation, isOwned))
    }

    fun release(body: Int, signature: Signature, reclaim: Int) {
        flow.start()
        val value = calls.invoke(body, signature, IntArray(signature.parameters.size, context::parameter))
        if (!flow.isReachable) return
        builder.call(reclaim, MirType.VOID, context.parameter(0))
        function.returnValue(value)
    }

    private fun check(guard: Guard, result: Representation) {
        val value = context.parameter(guard.parameter)
        if (guard.barrier == null) return function.casts.require(value, guard.bounds)
        val isValid = flow.split(function.casts.isInstance(value, guard.bounds))
        val accepted = flow.join()
        flow.jump(accepted)
        flow.enterFalse(isValid)
        function.returnValue(
            when (guard.barrier) {
                Barrier.FALSE -> builder.const(MirType.I1, 0)
                Barrier.NULL -> builder.nullRef(result.type)
                Barrier.INDEX -> builder.const(MirType.I32, -1)
            },
        )
        flow.place(accepted)
    }

    fun convert(method: Declaration, slot: FieldSlot, signature: Signature) {
        flow.start()
        val parameters = signature.parameters.drop(1)
        val name = if (method.isSuspend) "kotlin.coroutines/SuspendFunction" else "kotlin/Function"
        val invoke = program.dispatch.selector(checkNotNull(program.resolver.functionNamed("$name${if (method.isSuspend) parameters.size - 1 else parameters.size}.invoke")))
        val target = heap.load(context.parameter(0), slot)
        val arguments = parameters.mapIndexed { index, representation ->
            function.coerce(context.parameter(index + 1), representation, Representation.REFERENCE)
        }
        val value = calls.invoke(invoke.index, invoke.signature, intArrayOf(target, *arguments.toIntArray()))
        val result = function.coerce(value, Representation.REFERENCE, signature.result)
        free(value, Representation.REFERENCE, signature.result)
        function.returnValue(result)
    }

    fun box(representation: Representation, first: Int, table: Int) {
        flow.start()
        val value = context.parameter(0)
        val distance = builder.binary(MirOp.SUB, value, builder.const(representation.type, first.toLong()))
        val last = builder.const(representation.type, BoxTable.COUNT - 1L)
        val isCached = flow.split(builder.compare(IntPredicate.ULE, distance, last))
        val index = if (representation.type == MirType.I64) distance else builder.convert(MirOp.ZEXT, distance, MirType.I64)
        val offset = builder.binary(MirOp.MUL, index, builder.const(MirType.I64, BoxTable.BOX_SIZE.toLong()))
        val type = program.classes.box(representation)
        function.returnValue(builder.toReference(builder.binary(MirOp.ADD, builder.addressBits(builder.globalAddress(table)), offset), type.typeInfo))
        flow.enterFalse(isCached)
        val box = heap.allocate(type.typeInfo, type.layout)
        heap.initialize(builder.offset(box, ObjectLayout.HEADER_SIZE), representation, value, AliasGroup.BOX)
        function.returnValue(box)
    }

    fun describe() {
        flow.start()
        val getter = program.dispatch.selector(program.known.throwableMessage)
        val message = calls.invoke(getter.index, getter.signature, intArrayOf(context.parameter(0)))
        function.returnValue(builder.call(program.runtime.describe, MirType.REF, context.parameter(0), message))
    }

    fun commonFrames(function: Declaration) {
        flow.start()
        val throwable = program.known.throwable
        val top = heap.loadReference(context.parameter(0), slot(checkNotNull(function.owner), "top"))
        val traces = intArrayOf(top, context.parameter(1)).map { heap.loadReference(it, slot(throwable, "stackTrace")) }
        this.function.returnValue(builder.call(program.external(COMMON_FRAMES, COMMON_FRAMES_SIGNATURE), MirType.I32, *traces.toIntArray()))
    }

    private fun slot(owner: Declaration, field: String): Int =
        program.shapes.of(owner).slot(owner.fields.first { it.simpleName == field }).offset

    fun main(main: Declaration?, initializers: List<Int>, isStressed: Boolean, processorLimit: Int?, prologue: List<Int>, epilogue: Int?) {
        flow.start()
        if (isStressed) builder.call(program.runtime.setStress, MirType.VOID, builder.const(MirType.I1, 1))
        if (processorLimit != null) builder.call(program.runtime.limitVectors, MirType.VOID, builder.const(MirType.I32, processorLimit.toLong()))
        val onFailure = if (program.runtime.throwsExceptions) flow.join() else null
        flow.handler = onFailure
        (prologue + initializers).forEach { flow.call(it, MirType.VOID) }
        if (main != null) start(main)
        flow.handler = null
        if (epilogue != null) flow.call(epilogue, MirType.VOID)
        function.returnValue(Flow.NONE)
        if (onFailure != null) reportFailure(onFailure)
    }

    private fun start(main: Declaration) {
        val signature = program.signature(main)
        val arguments = IntArray(signature.parameters.size) {
            calls.invoke(program.external(ARGUMENTS, PROGRAM_ARGUMENTS), PROGRAM_ARGUMENTS, IntArray(0))
        }
        calls.invoke(program.function(main), signature, arguments)
    }

    fun callback(target: Declaration, signature: Signature, types: ForeignSignature, passing: ForeignPassing) = guarded {
        ForeignConversions(context, function).callback(target, signature, types, passing)
    }

    fun guarded(body: () -> Unit) {
        flow.start()
        val onFailure = flow.join()
        flow.handler = onFailure
        body()
        flow.handler = null
        reportFailure(onFailure)
    }

    fun runtimeCall(target: Declaration, signature: Signature, catches: Boolean) {
        flow.start()
        val onFailure = flow.join()
        if (catches) flow.handler = onFailure
        val value = calls.invoke(program.function(target), signature, IntArray(signature.parameters.size, context::parameter))
        if (!catches) return function.returnValue(value)
        flow.handler = null
        if (signature.result.isValue) builder.store(context.parameter(signature.parameters.size), value, signature.result.alignment)
        function.returnValue(builder.nullRef())
        if (onFailure.edges.isEmpty()) return
        flow.place(onFailure)
        function.returnValue(heap.exception())
    }

    private fun reportFailure(onFailure: Join) {
        flow.place(onFailure)
        if (program.isLowered(SET_HOOK)) {
            calls.invoke(program.external(PROCESS_UNHANDLED, HANDLER), HANDLER, intArrayOf(heap.exception()))
            return flow.fail(program.external(TERMINATE, HANDLER), heap.exception())
        }
        val describe = program.known.describeThrowable
        val text = calls.invoke(program.function(describe), program.signature(describe), intArrayOf(heap.exception()))
        flow.fail(program.runtime.reportUncaught, text)
    }

    private companion object {
        const val SET_HOOK = "kotlin.native/setUnhandledExceptionHook"
        const val PROCESS_UNHANDLED = "Kotlin_processUnhandledException"
        const val TERMINATE = "Kotlin_terminateWithUnhandledException"
        val HANDLER = Signature(listOf(Representation.REFERENCE), Representation.UNIT)
        const val COMMON_FRAMES = "sora_common_frames"
        val COMMON_FRAMES_SIGNATURE = Signature(listOf(Representation.REFERENCE, Representation.REFERENCE), Representation.INT)
        const val ARGUMENTS = "sora_arguments"
        val PROGRAM_ARGUMENTS = Signature(emptyList(), Representation.REFERENCE)
    }
}
