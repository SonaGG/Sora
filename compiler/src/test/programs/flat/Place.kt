package flat

data class Place(val x: Float, val y: Float) {
    operator fun plus(other: Place) = Place(x + other.x, y + other.y)

    operator fun times(factor: Float) = Place(x * factor, y * factor)

    fun limited(most: Float): Place = if (x > most) Place(most, y) else this
}
