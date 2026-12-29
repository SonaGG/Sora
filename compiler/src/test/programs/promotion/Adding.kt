package promotion

class Adding(private val bias: Int) : Rule {
    override fun apply(spot: Spot, factor: Int): Int {
        var total = bias
        for (step in 0..<factor) total += spot.x * step + spot.y
        return total
    }
}
