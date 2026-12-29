package gg.sona.sora.games.world

import kotlin.random.Random

class TileMap(val size: Int, random: Random) {
    private val tiles = Array(size) { Array(size) { Tile.GRASS } }

    init {
        repeat(size * size / 160) { place(random, Tile.WALL, random.nextInt(2, 9), random.nextInt(1, 3)) }
        repeat(size * size / 400) { place(random, Tile.SWAMP, random.nextInt(3, 9), random.nextInt(3, 9)) }
    }

    operator fun get(point: GridPoint) = tiles.getOrNull(point.y)?.getOrNull(point.x) ?: Tile.WALL

    fun isWalkable(point: GridPoint) = this[point].isWalkable

    fun costAt(point: GridPoint) = this[point].cost

    fun tileAt(position: Vector) = this[pointAt(position)]

    fun pointAt(position: Vector) = GridPoint(position.x.toInt(), position.y.toInt())

    fun randomFloor(random: Random): GridPoint =
        generateSequence { GridPoint(random.nextInt(size), random.nextInt(size)) }.first(::isWalkable)

    private fun place(random: Random, tile: Tile, length: Int, thickness: Int) {
        val isHorizontal = random.nextBoolean()
        val left = random.nextInt(size)
        val top = random.nextInt(size)
        val width = if (isHorizontal) length else thickness
        val height = if (isHorizontal) thickness else length
        for (y in top until minOf(top + height, size)) for (x in left until minOf(left + width, size)) tiles[y][x] = tile
    }
}
