package gg.sona.sora.games.raycaster

import kotlin.math.abs
import kotlin.random.Random

class Textures(random: Random) {
    private val noise = IntArray(Texture.SIZE * Texture.SIZE) { random.nextInt(40) }

    val floor = Texture { x, y -> if ((x / 32 + y / 32) % 2 == 0) shade(x, y, 110, 100, 90) else shade(x, y, 70, 75, 85) }

    val ceiling = Texture { x, y -> if (x % 16 == 0 || y % 16 == 0) Color(30, 30, 40) else shade(x, y, 60, 60, 90) }

    val walls = listOf(
        Texture { x, y -> if (y % 16 == 0 || (x + y / 16 % 2 * 16) % 32 == 0) Color(90, 90, 90) else shade(x, y, 170, 60, 40) },
        Texture { x, y -> if (x % 32 < 2 || y % 32 < 2) Color(40, 40, 40) else shade(x, y, 110, 120, 130) },
        Texture { x, y -> shade(x, y, 60 + (x xor y), 90, 40) },
    )

    val sprites = listOf(
        Texture { x, y -> if (squared(x, y) < 700) shade(x, y, 200, 180 - y, 40) else TRANSPARENT },
        Texture { x, y -> if (abs(x - 32) < 6 + y / 6) shade(x, y, 40, 160, 90) else TRANSPARENT },
    )

    private fun shade(x: Int, y: Int, red: Int, green: Int, blue: Int): Color {
        val change = noise[y * Texture.SIZE + x]
        return Color(red + change, green + change, blue + change)
    }

    private fun squared(x: Int, y: Int) = (x - 32) * (x - 32) + (y - 32) * (y - 32)

    companion object {
        val TRANSPARENT = Color(0xFF00FF)
    }
}
