package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class ForeignInvocation(val result: MirType, val values: IntArray, val fixedCount: Int, val hasTarget: Boolean)
