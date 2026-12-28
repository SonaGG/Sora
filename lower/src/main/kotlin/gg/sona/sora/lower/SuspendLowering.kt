package gg.sona.sora.lower

import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirType

internal class SuspendLowering(private val context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering) {
    private val program = context.program
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow
    private val emission = context.emission

    fun lower(name: String, node: Int): Int = when (name) {
        CONTINUATION -> suspend()
        RETURN -> {
            val value = function.lower(tree[node, Slot.ARGUMENTS], Representation.REFERENCE)
            if (flow.isReachable) resume(value, node) else Flow.NONE
        }
        else -> {
            val getter = program.dispatch.selector(program.coroutines.context)
            calls.invoke(getter.index, getter.signature, intArrayOf(completion()))
        }
    }

    fun suspend(): Int {
        completion()
        return builder.suspend().also { emission.suspension = it }
    }

    fun resume(value: Int, node: Int): Int {
        val representation = function.representation(node)
        val entry = flow.join()
        flow.jump(entry)
        flow.place(entry)
        val result = builder.resume(value, emission.suspension, representation == Representation.UNIT)
        val done = flow.join()
        val isResumed = flow.split(builder.resumed())
        flow.call(program.function(program.coroutines.throwOnFailure), MirType.VOID, result)
        flow.jump(done)
        flow.enterFalse(isResumed)
        flow.jump(done)
        flow.place(done)
        if (representation == Representation.NOTHING) {
            builder.unreachable()
            flow.stop()
        }
        return function.coerce(result, Representation.REFERENCE, representation)
    }

    private fun completion(): Int {
        if (emission.completion == Flow.NONE) throw UnsupportedFeatureException("Suspension outside a suspending function")
        return builder.parameter(emission.completion)
    }

    companion object {
        private const val CONTINUATION = "kotlin.native.internal/getContinuation"
        private const val RETURN = "kotlin.native.internal/returnIfSuspended"
        val INTRINSICS = setOf(
            CONTINUATION,
            RETURN,
            "kotlin.native.internal/getCoroutineContext",
            "kotlin.coroutines/coroutineContext.<get-coroutineContext>",
        )
        const val COMMON_SUSPEND = "kotlin.coroutines.intrinsics/suspendCoroutineUninterceptedOrReturn"
    }
}
