package setup

interface Lettered {
    companion {
        val letters = note("letters")
    }

    fun letter(): Char = 'a'
}
