package forbidden.virtual

internal class Copied(private val text: String) : Node {
    override fun evaluate(): Int = text.toCharArray().size
}
