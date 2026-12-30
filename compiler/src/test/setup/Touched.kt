package setup

class Touched {
    companion {
        val state = note("state")
    }

    companion object {
        fun touch() = note("touch")
    }
}
