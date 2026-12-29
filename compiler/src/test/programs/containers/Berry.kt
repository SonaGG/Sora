package containers

class Berry(private val color: String = "red") : Item {
    override val name get() = "$color berry"
}
