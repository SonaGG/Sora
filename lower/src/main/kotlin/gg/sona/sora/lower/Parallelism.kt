package gg.sona.sora.lower

fun interface Parallelism {
    fun forEach(count: Int, action: (Int) -> Unit)

    companion object {
        val NONE = Parallelism { count, action -> repeat(count, action) }
    }
}
