package containers

class Apple(private val size: Int = 1) : Item {
    override val name get() = "apple$size"
}
