package values

value class Meters(val amount: Int) : Measured {
    init {
        require(amount >= 0) { "negative $amount" }
    }

    constructor(kilometers: Int, meters: Int) : this(kilometers * 1000 + meters)

    operator fun plus(other: Meters): Meters = Meters(amount + other.amount)

    override fun describe(): String = "$amount m"
}
