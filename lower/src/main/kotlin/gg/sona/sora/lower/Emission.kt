package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction

internal class Emission(val target: MirFunction, runtime: RuntimeSymbols) {
    val builder = MirBuilder(target)
    val heap = HeapEmitter(builder, runtime)
    val flow = Flow(builder, heap)
    var completion = Flow.NONE
    var suspension = Flow.NONE
    val regions = Regions(flow)
}
