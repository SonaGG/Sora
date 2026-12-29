package gg.sona.sora.games.world

enum class Tile(val isWalkable: Boolean, val cost: Int, val drag: Float) {
    GRASS(true, 1, 1f),
    SWAMP(true, 4, 0.4f),
    WALL(false, 1000, 0f),
}
