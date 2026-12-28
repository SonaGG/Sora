package marking

class Forest(size: Int, private var state: Int) {
    private val trees = Array(size) { Node.tree(DEPTH, it) }

    fun change(rounds: Int) {
        for (round in 0 until rounds) {
            state = state * 1103515245 + 12345
            val index = (state ushr 8) % trees.size
            if (state and 3 == 0) move(index, (index + 1) % trees.size) else trees[index] = Node.tree(DEPTH, round)
        }
    }

    fun count(): Int = trees.sumOf { it.count(it.key) }

    private fun move(from: Int, to: Int) {
        val moved = trees[from]
        val left = moved.left
        moved.left = moved.right
        moved.right = left
        trees[from] = trees[to]
        trees[to] = moved
    }

    private companion object {
        const val DEPTH = 7
    }
}
