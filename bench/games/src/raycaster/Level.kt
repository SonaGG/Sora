package gg.sona.sora.games.raycaster

import kotlin.random.Random

class Level(random: Random) {
    private val cells = Array(SIZE) { y -> IntArray(SIZE) { x -> cellAt(random, x, y) } }

    val sprites = List(120) {
        val angle = random.nextInt(4096)
        Sprite(random.nextFloat() * SIZE, random.nextFloat() * SIZE, random.nextInt(2), random.nextFloat() * 0.6f + 0.2f, angle)
    }

    operator fun get(x: Int, y: Int) = if (x in 0 until SIZE && y in 0 until SIZE) cells[y][x] else 1

    private fun cellAt(random: Random, x: Int, y: Int): Int {
        val isBorder = x == 0 || y == 0 || x == SIZE - 1 || y == SIZE - 1
        val offset = (x - SIZE / 2) * (x - SIZE / 2) + (y - SIZE / 2) * (y - SIZE / 2)
        val isPath = offset in 60..150
        return if (isBorder || (!isPath && random.nextInt(5) == 0)) random.nextInt(1, 4) else 0
    }

    companion object {
        const val SIZE = 32
    }
}
