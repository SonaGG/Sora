package marking

class Node(var left: Node?, var right: Node?, val key: Int) {
    private val check = key * 7

    fun count(expected: Int): Int {
        check(key == expected && check == expected * 7) { "corrupt node $key" }
        return 1 + (left?.count(expected) ?: 0) + (right?.count(expected) ?: 0)
    }

    companion object {
        fun tree(depth: Int, key: Int): Node = if (depth == 0) Node(null, null, key) else Node(tree(depth - 1, key), tree(depth - 1, key), key)
    }
}
