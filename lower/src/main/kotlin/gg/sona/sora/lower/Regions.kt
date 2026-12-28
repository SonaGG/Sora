package gg.sona.sora.lower

internal class Regions(private val flow: Flow) {
    private val regions = ArrayList<FinallyRegion>()

    val depth: Int get() = regions.size

    fun enter(region: FinallyRegion) = regions.add(region)

    fun leave() = regions.removeLast()

    fun unwindTo(depth: Int) {
        if (regions.size <= depth) return
        val saved = regions.toList()
        val handler = flow.handler
        while (regions.size > depth) {
            val region = regions.removeLast()
            flow.handler = region.outerHandler
            region.function.lowerStatement(region.node)
        }
        regions.clear()
        regions.addAll(saved)
        flow.handler = handler
    }
}
