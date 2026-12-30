package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction

internal class Emission(val target: MirFunction, runtime: RuntimeSymbols, signature: Signature? = null) {
    val builder = MirBuilder(target)
    val heap = HeapEmitter(builder, runtime)
    val flow = Flow(builder, heap)
    var completion = Flow.NONE
    var suspension = Flow.NONE
    val regions = Regions(flow)
    private val parameters = signature?.takeIf { it.parameters.any(Representation::isTuple) }?.let(::received)

    fun parameter(index: Int): Int = parameters?.get(index) ?: builder.parameter(index)

    private fun received(signature: Signature): IntArray {
        var next = 0
        return IntArray(signature.parameters.size) { index ->
            val representation = signature.parameters[index]
            val parts = IntArray(representation.leaves.size) { builder.parameter(next + it) }
            next += parts.size
            if (representation.isTuple) heap.tuples.create(parts) else parts.single()
        }
    }
}
