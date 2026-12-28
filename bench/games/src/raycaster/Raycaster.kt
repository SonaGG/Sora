package gg.sona.sora.games.raycaster

import kotlin.math.abs
import kotlin.math.floor

class Raycaster(private val level: Level) {
    fun cast(camera: Camera, offset: Float): Hit {
        val rayX = camera.directionX + camera.planeX * offset
        val rayY = camera.directionY + camera.planeY * offset
        var cellX = camera.x.toInt()
        var cellY = camera.y.toInt()
        val deltaX = if (rayX == 0f) FAR else abs(1f / rayX)
        val deltaY = if (rayY == 0f) FAR else abs(1f / rayY)
        val stepX = if (rayX < 0) -1 else 1
        val stepY = if (rayY < 0) -1 else 1
        var sideX = (if (rayX < 0) camera.x - cellX else cellX + 1f - camera.x) * deltaX
        var sideY = (if (rayY < 0) camera.y - cellY else cellY + 1f - camera.y) * deltaY
        var isSide = false
        while (level[cellX, cellY] == 0) {
            isSide = sideX >= sideY
            if (isSide) {
                sideY += deltaY
                cellY += stepY
            } else {
                sideX += deltaX
                cellX += stepX
            }
        }
        val distance = maxOf(if (isSide) sideY - deltaY else sideX - deltaX, 0.05f)
        val place = if (isSide) camera.x + distance * rayX else camera.y + distance * rayY
        return Hit(distance, level[cellX, cellY], ((place - floor(place)) * Texture.SIZE).toInt(), isSide)
    }

    private companion object {
        const val FAR = 1e9f
    }
}
