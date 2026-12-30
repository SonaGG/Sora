package forbidden.virtual

internal class Constant(private val value: Int) : Node {
    override fun evaluate(): Int = value
}
