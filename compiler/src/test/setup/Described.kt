package setup

interface Described {
    companion object {
        val text = note("Described")
    }

    fun describe(): String
}
