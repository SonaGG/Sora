package gg.sona.sora.games.world

data class GridPoint(val x: Int, val y: Int) {
    val center get() = Vector(x + 0.5f, y + 0.5f)
}
