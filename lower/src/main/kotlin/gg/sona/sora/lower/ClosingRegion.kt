package gg.sona.sora.lower

import gg.sona.sora.lower.ownership.Spot
import gg.sona.sora.lower.ownership.ir.Closer

internal class ClosingRegion(
    private val closings: ClosingLowering,
    val owner: Spot,
    val closer: Closer,
    val isOwned: Int,
    val onFailure: Join,
    outerHandler: Join?,
) : Region(outerHandler) {
    override fun finish() = closings.close(this)
}
