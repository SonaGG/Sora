package gg.sona.sora.lower.flattening

import gg.sona.sora.mir.IntBuffer

internal class FieldPlan(val content: FlatContent, val isStable: Boolean, val node: Int) {
    val loads = IntBuffer(2)
    val stored = IntBuffer(2)
}
