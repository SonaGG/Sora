package gg.sona.sora.programs

internal class Tree(private val left: Tree?, private val right: Tree?) {
    fun count(): Long = 1 + (left?.count() ?: 0) + (right?.count() ?: 0)

    companion object {
        fun create(depth: Int): Tree = if (depth == 0) Tree(null, null) else Tree(create(depth - 1), create(depth - 1))
    }
}
