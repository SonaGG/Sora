package gg.sona.sora.games.world

import kotlin.math.abs

class Pathfinder(private val map: TileMap) {
    fun find(start: GridPoint, goal: GridPoint): List<GridPoint>? {
        val open = BinaryHeap(compareBy<PathNode> { it.estimate }.thenByDescending { it.cost })
        val best = HashMap<GridPoint, Int>()
        open.push(PathNode(start, null, 0, distance(start, goal)))
        best[start] = 0
        var expanded = 0
        while (open.isNotEmpty() && expanded++ < LIMIT) {
            val node = open.pop()
            if (node.point == goal) return node.steps.map { it.point }.toList().asReversed()
            if (node.cost > best.getValue(node.point)) continue
            for (next in neighbors(node.point)) {
                val cost = node.cost + map.costAt(next)
                if (cost >= (best[next] ?: Int.MAX_VALUE)) continue
                best[next] = cost
                open.push(PathNode(next, node, cost, cost + distance(next, goal)))
            }
        }
        return null
    }

    private fun neighbors(point: GridPoint) = DIRECTIONS
        .map { (x, y) -> GridPoint(point.x + x, point.y + y) }
        .filter(map::isWalkable)

    private fun distance(first: GridPoint, second: GridPoint) = abs(first.x - second.x) + abs(first.y - second.y)

    private companion object {
        const val LIMIT = 600
        val DIRECTIONS = listOf(1 to 0, 0 to 1, -1 to 0, 0 to -1)
    }
}
