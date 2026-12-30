package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class DefaultsLowering(private val context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering, private val entry: EntryLowering) {
    private val program = context.program
    private val flow = context.flow
    private val locals = function.locals
    private val closings = function.closings

    fun lower(target: Declaration, isMissing: BooleanArray) {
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
        for (index in isMissing.indices) if (!isMissing[index]) arguments[index + first] = context.parameter(provided++)
        if (target.isSuspend) arguments[arguments.lastIndex] = context.parameter(provided)
        val depth = closings.depth
        for (index in isMissing.indices) if (!isMissing[index]) bind(target, index, arguments[index + first], signature.parameters[index + first])
        for (index in isMissing.indices) {
            if (!isMissing[index]) continue
            val representation = signature.parameters[index + first]
            val value = function.lower(context.initializer(target, target.parameters[index]), representation)
            if (!flow.isReachable) return closings.giveFrom(depth)
            arguments[index + first] = value
            bind(target, index, value, representation)
        }
        closings.giveFrom(depth)
        val value = calls.invoke(calls.target(target), signature, arguments)
        if (flow.isReachable) function.returnValue(value)
    }

    private fun bind(target: Declaration, index: Int, value: Int, representation: Representation) {
        val parameter = target.parameters[index]
        locals.bind(target, parameter, value, representation)
        closings.open(target.tree[parameter, Slot.SYMBOL])
    }
}
