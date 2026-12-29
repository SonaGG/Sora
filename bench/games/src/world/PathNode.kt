package gg.sona.sora.games.world

class PathNode(val point: GridPoint, val parent: PathNode?, val cost: Int, val estimate: Int) {
    val steps: Sequence<PathNode> get() = generateSequence(this) { it.parent }
}
