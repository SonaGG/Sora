package tuples

class Fixed(private val origin: Vector) : Described {
    override fun describe(): String = "fixed"

    override fun moved(by: Vector): Vector = origin
}
