package companions

value class Size(val value: Int) {
    fun twice(): Int = value * 2

    companion object {
        val created = "Size companion".also(::println)
    }
}
