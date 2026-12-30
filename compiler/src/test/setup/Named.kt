package setup

interface Named : Described {
    companion object {
        val name = note("Named")
    }

    fun title(): String = "title"
}
