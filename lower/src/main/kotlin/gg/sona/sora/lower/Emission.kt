package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction

internal class Emission(target: MirFunction, runtime: RuntimeSymbols) {
    val builder = MirBuilder(target)
    val heap = HeapEmitter(builder, runtime)
    val flow = Flow(builder, heap)
    val regions = Regions(flow)
}
