package setup

class Constant : Middle(), Drawn {
    override fun describe(): String = "constant"

    companion object : Root() {
        const val LIMIT = 4
        val limit = 5
    }
}
