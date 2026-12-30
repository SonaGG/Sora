package setup

interface Sized {
    companion {
        val unit = note("unit")
    }

    fun half(): Int = 1
}
