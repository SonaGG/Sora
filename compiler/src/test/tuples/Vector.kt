package tuples

value class Vector(val x: Float, val y: Float, val z: Float) {
    constructor(all: Float) : this(all, all, all)

    val squared: Float get() = dot(this)

    operator fun plus(other: Vector) = Vector(x + other.x, y + other.y, z + other.z)

    operator fun times(factor: Float) = Vector(x * factor, y * factor, z * factor)

    fun dot(other: Vector): Float = x * other.x + y * other.y + z * other.z

    companion object {
        val UP = Vector(0f, 1f, 0f)
    }
}
