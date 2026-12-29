package companions

value class Amount(val value: Int) {
    companion object {
        val created = "Amount companion".also(::println)
    }
}
