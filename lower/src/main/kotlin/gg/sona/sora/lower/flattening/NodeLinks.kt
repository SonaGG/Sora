package gg.sona.sora.lower.flattening

import gg.sona.sora.mir.IntBuffer

internal class NodeLinks {
    private val heads = IntBuffer()
    private val targets = IntBuffer()
    private val nexts = IntBuffer()

    fun addNode() {
        heads.add(NONE)
    }

    fun link(source: Int, target: Int) {
        targets.add(target)
        heads[source] = nexts.add(heads[source])
    }

    inline fun forEach(source: Int, action: (Int) -> Unit) {
        var link = first(source)
        while (link != NONE) {
            action(target(link))
            link = next(link)
        }
    }

    fun first(source: Int): Int = heads[source]

    fun target(link: Int): Int = targets[link]

    fun next(link: Int): Int = nexts[link]

    companion object {
        const val NONE = -1
    }
}
