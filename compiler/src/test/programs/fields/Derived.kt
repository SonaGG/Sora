package fields

class Derived(private val text: String) : Base() {
    private val length = text.length
    private val shape: Shape = Square(length)

    override fun describe(): String = "${describe(text)} $length ${describe((shape as Shape?)?.area())}" + if (length > 0) " from ${seen()}" else ""
}
