package companions

value class Length(val value: Int) {
    constructor(text: String) : this(text.length)

    companion object {
        val created = "Length companion".also(::println)
    }
}
