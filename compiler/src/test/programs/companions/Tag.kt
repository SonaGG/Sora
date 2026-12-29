package companions

value class Tag(val name: String) {
    companion object {
        val created = "Tag companion".also(::println)
    }
}
