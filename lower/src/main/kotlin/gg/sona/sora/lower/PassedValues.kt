package gg.sona.sora.lower

internal class PassedValues(private val closings: ClosingLowering, private val call: Int) {
    private val depth = closings.depth
    private val lent = ArrayList<ClosingRegion>(0)

    inline fun lower(node: Int, representation: Representation, action: () -> Int): Int {
        val value = closings.lend(node, action)
        closings.takeLent()?.let(lent::add)
        closings.hold(call, node, value, representation)
        return value
    }

    fun finish() {
        lent.forEach(closings::give)
        closings.giveFrom(depth)
    }
}
