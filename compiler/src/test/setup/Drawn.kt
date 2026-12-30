package setup

interface Drawn {
    companion {
        val shade = note("Drawn")
    }

    val depth: Int get() = 1
}
