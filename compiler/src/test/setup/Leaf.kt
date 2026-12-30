package setup

class Leaf : Middle(), Drawn {
    companion {
        val value = note("Leaf")
    }

    override fun describe(): String = "leaf"
}
