package gg.sona.sora.lower

import gg.sona.sora.lower.ownership.Spot

internal class Regions(private val flow: Flow) {
    private val regions = ArrayList<Region>()

    val depth: Int get() = regions.size

    fun enter(region: Region) = regions.add(region)

    fun leave() = regions.removeLast()

    fun closing(owner: Spot): ClosingRegion? = regions.lastOrNull { it is ClosingRegion && it.owner == owner } as ClosingRegion?

    fun closingFrom(depth: Int): List<ClosingRegion> = regions.drop(depth).filterIsInstance<ClosingRegion>()

    fun unwindTo(depth: Int) {
        if (regions.size <= depth) return
        val saved = regions.toList()
        val handler = flow.handler
        while (regions.size > depth) {
            val region = regions.removeLast()
            flow.handler = region.outerHandler
            region.finish()
        }
        regions.clear()
        regions.addAll(saved)
        flow.handler = handler
    }
}
