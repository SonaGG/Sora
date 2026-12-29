package gg.sona.sora.games.raycaster

import gg.sona.sora.games.common.SineTable

data class Camera(val x: Float, val y: Float, val directionX: Float, val directionY: Float) {
    val planeX get() = -directionY * FIELD_OF_VIEW
    val planeY get() = directionX * FIELD_OF_VIEW

    companion object {
        const val FIELD_OF_VIEW = 0.8f

        fun at(frame: Int): Camera {
            val turn = frame * 3
            val heading = turn + 1024 + (SineTable.sine(frame * 11) * 500f).toInt()
            return Camera(
                Level.SIZE / 2 + SineTable.cosine(turn) * 10f,
                Level.SIZE / 2 + SineTable.sine(turn) * 10f,
                SineTable.cosine(heading),
                SineTable.sine(heading),
            )
        }
    }
}
