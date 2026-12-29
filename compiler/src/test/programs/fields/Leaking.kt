package fields

class Leaking(text: String) {
    private val before: String = text + "!"
    private val number: Int
    private val after: String
    private val shape: Shape

    init {
        Registry.accept(this)
        number = text.length
        after = text + "?"
        Registry.accept(this)
        shape = Circle(number)
    }

    fun describe(): String = "${describe(before)} $number ${describe(after)} ${describe((shape as Shape?)?.area())}"
}
