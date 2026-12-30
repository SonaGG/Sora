package setup

interface Painted {
    companion object {
        val brush = note("brush")
    }

    fun paint() = note("paint")
}
