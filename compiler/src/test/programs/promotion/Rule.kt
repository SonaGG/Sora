package promotion

interface Rule {
    fun apply(spot: Spot, factor: Int): Int
}
