package evaluated

enum class Tile(val isWalkable: Boolean, val cost: Int, val drag: Float) {
    GRASS(true, 1, 1f),
    SWAMP(true, 2 * 2, 0.4f),
    WALL(false, 1000, 0f);

    val doubled = cost * 2
    var visits = 0
}
