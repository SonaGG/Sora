package promotion

object Scaling : Rule {
    override fun apply(spot: Spot, factor: Int): Int {
        var total = 1
        for (step in 1..factor) total = (total * spot.x + spot.y * step) % 10_007
        return total
    }
}
