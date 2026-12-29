package gg.sona.sora.games.raycaster

class SceneRenderer(private val level: Level, private val textures: Textures, private val canvas: Canvas) {
    private val raycaster = Raycaster(level)
    private val depths = FloatArray(canvas.width)

    fun render(camera: Camera, frame: Int) {
        drawPlanes(camera)
        for (x in 0 until canvas.width) drawWall(x, raycaster.cast(camera, 2f * x / canvas.width - 1f))
        level.sprites.map { it.at(frame) }
            .map { VisibleSprite.of(it, camera) }
            .filter { it.depth > 0.3f }
            .sortedByDescending { it.depth }
            .forEach(::drawSprite)
        drawMap(camera)
    }

    private fun drawPlanes(camera: Camera) {
        val leftX = camera.directionX - camera.planeX
        val leftY = camera.directionY - camera.planeY
        for (y in canvas.height / 2 + 1 until canvas.height) {
            val distance = canvas.height * 0.5f / (y - canvas.height / 2)
            val stepX = distance * camera.planeX * 2f / canvas.width
            val stepY = distance * camera.planeY * 2f / canvas.width
            var floorX = camera.x + distance * leftX
            var floorY = camera.y + distance * leftY
            val fog = fogAt(distance)
            for (x in 0 until canvas.width) {
                val textureX = (floorX * Texture.SIZE).toInt()
                val textureY = (floorY * Texture.SIZE).toInt()
                canvas[x, y] = textures.floor[textureX, textureY].mixed(FOG, fog).packed
                canvas[x, canvas.height - y - 1] = textures.ceiling[textureX, textureY].mixed(FOG, fog).packed
                floorX += stepX
                floorY += stepY
            }
        }
    }

    private fun drawWall(x: Int, hit: Hit) {
        depths[x] = hit.distance
        val height = (canvas.height / hit.distance).toInt()
        val top = (canvas.height - height) / 2
        val texture = textures.walls[hit.wall - 1]
        val light = if (hit.isSide) 170 else 256
        val fog = fogAt(hit.distance)
        for (y in top.coerceAtLeast(0)..(top + height).coerceAtMost(canvas.height - 1)) {
            val textureY = (y - top) * Texture.SIZE / height
            canvas[x, y] = texture[hit.column, textureY].lit(light).mixed(FOG, fog).packed
        }
    }

    private fun drawSprite(sprite: VisibleSprite) {
        val size = (canvas.height / sprite.depth).toInt()
        val left = ((sprite.offset + 1f) * canvas.width / 2f).toInt() - size / 2
        val top = (canvas.height - size) / 2
        val texture = textures.sprites[sprite.texture]
        val fog = fogAt(sprite.depth)
        for (x in left.coerceAtLeast(0) until (left + size).coerceAtMost(canvas.width)) {
            if (depths[x] < sprite.depth) continue
            for (y in top.coerceAtLeast(0) until (top + size).coerceAtMost(canvas.height)) {
                val color = texture[(x - left) * Texture.SIZE / size, (y - top) * Texture.SIZE / size]
                if (color != Textures.TRANSPARENT) canvas[x, y] = color.mixed(FOG, fog).packed
            }
        }
    }

    private fun drawMap(camera: Camera) {
        for (y in 0 until Level.SIZE) for (x in 0 until Level.SIZE) {
            canvas.fill(8 + x * 3, 8 + y * 3, 3, 3, if (level[x, y] == 0) 0x202020 else 0xA0A0A0)
        }
        canvas.fill(8 + (camera.x * 3).toInt(), 8 + (camera.y * 3).toInt(), 3, 3, 0xFF3030)
    }

    private fun fogAt(distance: Float) = (distance * 14f).toInt().coerceAtMost(230)

    private companion object {
        val FOG = Color(18, 20, 30)
    }
}
