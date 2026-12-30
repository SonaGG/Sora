package setup

open class Middle : Root(), Named {
    companion {
        val value = note("Middle")
    }

    override fun describe(): String = "middle"
}
