package gg.sona.sora.lower.flattening

import gg.sona.sora.mir.IntBuffer

internal class ResultPlan(val content: FlatContent, val node: Int) {
    val calls = IntBuffer(2)
    val returned = IntBuffer(2)
    var returnsUnknown = false
}
