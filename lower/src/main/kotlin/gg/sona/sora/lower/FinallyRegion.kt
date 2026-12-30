package gg.sona.sora.lower

internal class FinallyRegion(private val function: FunctionLowering, private val node: Int, outerHandler: Join?) : Region(outerHandler) {
    override fun finish() = function.lowerStatement(node)
}
