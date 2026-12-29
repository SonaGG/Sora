package gg.sona.sora.games.raycaster

data class VisibleSprite(val depth: Float, val offset: Float, val texture: Int) {
    companion object {
        fun of(sprite: Sprite, camera: Camera): VisibleSprite {
            val x = sprite.x - camera.x
            val y = sprite.y - camera.y
            val depth = x * camera.directionX + y * camera.directionY
            val side = (y * camera.directionX - x * camera.directionY) / Camera.FIELD_OF_VIEW
            return VisibleSprite(depth, side / depth, sprite.texture)
        }
    }
}
