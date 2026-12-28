package gg.sona.sora.lower

internal class Regions(private val context: LoweringContext, private val function: FunctionLowering) {
    private val regions = ArrayList<FinallyRegion>()

    val depth: Int get() = regions.size

    fun enter(region: FinallyRegion) = regions.add(region)

    fun leave() = regions.removeLast()

    fun unwindTo(depth: Int) {
        if (regions.size <= depth) return
        val saved = regions.toList()
        val handler = context.flow.handler
        while (regions.size > depth) {
            val region = regions.removeLast()
            context.flow.handler = region.outerHandler
            function.lowerStatement(region.node)
        }
        regions.clear()
        regions.addAll(saved)
        context.flow.handler = handler
    }
}
