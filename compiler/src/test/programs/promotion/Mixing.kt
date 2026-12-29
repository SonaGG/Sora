package promotion

class Mixing(private val seed: Int) : Rule {
    override fun apply(spot: Spot, factor: Int): Int {
        var total = seed
        for (step in 0..factor) total = total * 31 % 1_009 + if (step % 2 == 0) spot.x else spot.y
        return total
    }
}
