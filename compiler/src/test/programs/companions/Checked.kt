package companions

value class Checked(val value: Int) {
    init {
        println("checks $value")
    }

    companion object {
        val created = "Checked companion".also(::println)
    }
}
