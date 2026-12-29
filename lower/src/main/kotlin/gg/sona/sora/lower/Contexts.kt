package gg.sona.sora.lower

import gg.sona.sora.mir.IntBuffer

internal class Contexts(private val base: Int, private val limit: Int = MAXIMUM) {
    private val sites = HashMap<Long, Int>()
    private val known = HashMap<Long, Int>()
    private val origins = IntBuffer()
    private val parents = IntBuffer()
    private val depths = IntBuffer()
    private val types = IntBuffer()

    val count: Int get() = types.size

    fun isContext(id: Int): Boolean = id >= base

    fun typeOf(id: Int): Int = if (id >= base) types[id - base] else id

    fun special(type: Int): Int = create(NONE, NONE, type)

    fun of(function: Int, instruction: Int, parent: Int, type: Int = NONE): Int {
        val site = sites.getOrPut(pack(function, instruction)) { sites.size }
        return known.getOrPut(pack(site, parent)) { ancestor(site, parent) ?: extend(site, parent, type) }
    }

    private fun ancestor(site: Int, parent: Int): Int? {
        var current = parent
        while (current != NONE && origins[current - base] != site) current = parents[current - base]
        return current.takeIf { it != NONE }
    }

    private fun extend(site: Int, parent: Int, type: Int): Int {
        val depth = if (parent == NONE) 0 else depths[parent - base] + 1
        return if (depth > DEEPEST || count >= limit) type else create(site, parent, type)
    }

    private fun create(site: Int, parent: Int, type: Int): Int {
        origins.add(site)
        parents.add(parent)
        depths.add(if (parent == NONE) 0 else depths[parent - base] + 1)
        return base + types.add(type)
    }

    companion object {
        fun pack(high: Int, low: Int): Long = high.toLong() shl Int.SIZE_BITS or (low.toLong() and 0xFFFF_FFFFL)

        const val NONE = -1
        private const val DEEPEST = 5
        private const val MAXIMUM = 200_000
    }
}
