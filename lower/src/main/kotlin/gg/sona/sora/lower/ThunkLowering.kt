package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class ThunkLowering(context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun bridge(callee: Int, signature: Signature, actual: Signature) {
        flow.start()
        val arguments = IntArray(signature.parameters.size) {
            function.coerce(builder.parameter(it), signature.parameters[it], actual.parameters[it])
        }
        val value = calls.invoke(callee, actual, arguments)
        if (flow.isReachable) function.returnValue(function.coerce(value, actual.result, signature.result))
    }

    fun convert(method: Declaration, slot: FieldSlot, signature: Signature) {
        flow.start()
        val parameters = signature.parameters.drop(1)
        val name = if (method.isSuspend) "kotlin.coroutines/SuspendFunction" else "kotlin/Function"
        val invoke = program.dispatch.selector(checkNotNull(program.resolver.functionNamed("$name${if (method.isSuspend) parameters.size - 1 else parameters.size}.invoke")))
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

    fun main(main: Declaration, initializers: List<Declaration>, isStressed: Boolean) {
        flow.start()
        if (isStressed) builder.call(program.runtime.setStress, MirType.VOID, builder.const(MirType.I1, 1))
        val onFailure = if (program.runtime.throwsExceptions) flow.join() else null
        flow.handler = onFailure
        initializers.forEach { calls.invoke(program.function(it), program.signature(it), IntArray(0)) }
        val signature = program.signature(main)
        val arguments = IntArray(signature.parameters.size) {
            calls.invoke(program.external(ARGUMENTS, PROGRAM_ARGUMENTS), PROGRAM_ARGUMENTS, IntArray(0))
        }
        calls.invoke(program.function(main), signature, arguments)
        flow.handler = null
        function.returnValue(Flow.NONE)
        if (onFailure != null) reportFailure(onFailure)
    }

    fun callback(target: Declaration, signature: Signature) {
        flow.start()
        val onFailure = flow.join()
        flow.handler = onFailure
        val arguments = IntArray(signature.parameters.size) { ForeignValues.import(builder, builder.parameter(it), signature.parameters[it]) }
        val value = calls.invoke(program.function(target), signature, arguments)
        flow.handler = null
        if (flow.isReachable) function.returnValue(ForeignValues.export(builder, value, signature.result))
        reportFailure(onFailure)
    }

    private fun reportFailure(onFailure: Join) {
        flow.place(onFailure)
        val toString = program.dispatch.selector(program.known.toString)
        val text = calls.invoke(toString.index, toString.signature, intArrayOf(heap.exception()))
        flow.fail(program.runtime.reportUncaught, text)
    }

    private companion object {
        const val ARGUMENTS = "sora_arguments"
        val PROGRAM_ARGUMENTS = Signature(emptyList(), Representation.REFERENCE)
    }
}
