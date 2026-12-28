package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class ThunkLowering(context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun bridge(callee: Int, signature: Signature, actual: Signature, guards: List<Guard>) {
        flow.start()
        for (guard in guards) check(guard, signature.result)
        val arguments = IntArray(signature.parameters.size) {
            function.coerce(builder.parameter(it), signature.parameters[it], actual.parameters[it])
        }
        val value = calls.invoke(callee, actual, arguments)
        if (flow.isReachable) function.returnValue(function.coerce(value, actual.result, signature.result))
    }

    private fun check(guard: Guard, result: Representation) {
        val value = builder.parameter(guard.parameter)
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
        val name = if (method.function.isSuspend) "kotlin.coroutines/SuspendFunction" else "kotlin/Function"
        val invoke = program.dispatch.selector(checkNotNull(program.resolver.functionNamed("$name${parameters.size}.invoke")))
        val target = heap.loadReference(builder.parameter(0), slot.offset)
        val arguments = parameters.mapIndexed { index, representation ->
            function.coerce(builder.parameter(index + 1), representation, Representation.REFERENCE)
        }
        val value = calls.invoke(invoke.index, invoke.signature, intArrayOf(target, *arguments.toIntArray()))
        function.returnValue(function.coerce(value, Representation.REFERENCE, signature.result))
    }

    fun describe() {
        flow.start()
        val getter = program.dispatch.selector(program.known.throwableMessage)
        val message = calls.invoke(getter.index, getter.signature, intArrayOf(builder.parameter(0)))
        function.returnValue(builder.call(program.runtime.describe, MirType.REF, builder.parameter(0), message))
    }

    fun main(main: Declaration, isStressed: Boolean) {
        flow.start()
        if (isStressed) builder.call(program.runtime.setStress, MirType.VOID, builder.const(MirType.I1, 1))
        val onFailure = if (program.runtime.throwsExceptions) flow.join() else null
        flow.handler = onFailure
        calls.invoke(program.function(main), program.signature(main), IntArray(0))
        flow.handler = null
        function.returnValue(Flow.NONE)
        if (onFailure == null) return
        flow.place(onFailure)
        val toString = program.dispatch.selector(program.known.toString)
        val text = calls.invoke(toString.index, toString.signature, intArrayOf(heap.exception()))
        flow.fail(program.runtime.reportUncaught, text)
    }
}
