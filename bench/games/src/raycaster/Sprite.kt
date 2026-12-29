package gg.sona.sora.games.raycaster

import gg.sona.sora.games.common.SineTable

data class Sprite(val x: Float, val y: Float, val texture: Int, val speed: Float, val angle: Int) {
    fun at(frame: Int) = copy(
        x = x + SineTable.cosine(angle + frame * 8) * speed,
        y = y + SineTable.sine(angle + frame * 8) * speed,
    )
}
