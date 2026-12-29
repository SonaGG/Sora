package gg.sona.sora.games.world

import kotlin.math.sqrt

data class Vector(val x: Float, val y: Float) {
    val length get() = sqrt(x * x + y * y)

    operator fun plus(other: Vector) = Vector(x + other.x, y + other.y)

    operator fun minus(other: Vector) = Vector(x - other.x, y - other.y)

    operator fun times(factor: Float) = Vector(x * factor, y * factor)

    fun distanceTo(other: Vector) = (this - other).length

    fun normalized(): Vector {
        val size = length
        return if (size < 0.0001f) ZERO else Vector(x / size, y / size)
    }

    fun limited(maximum: Float) = if (length > maximum) normalized() * maximum else this

    companion object {
        val ZERO = Vector(0f, 0f)
    }
}
