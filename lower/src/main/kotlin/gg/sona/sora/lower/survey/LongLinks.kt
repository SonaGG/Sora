package gg.sona.sora.lower.survey

internal class LongLinks {
    private var links = LongArray(2)
    private var size = 0

    fun add(target: Long, isCarried: Boolean) {
        val link = target shl 1 or if (isCarried) 1 else 0
        if (size > 0 && links[size - 1] == link) return
        if (size == links.size) links = links.copyOf(size * 2)
        links[size++] = link
    }

    inline fun forEach(action: (target: Long, isCarried: Boolean) -> Unit) {
        repeat(size) { action(links[it] ushr 1, links[it] and 1L != 0L) }
    }
}
