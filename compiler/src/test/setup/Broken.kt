package setup

open class Broken {
    companion object {
        init {
            note("broken")
            error("no setup")
        }
    }
}
