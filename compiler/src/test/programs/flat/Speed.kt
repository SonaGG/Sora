package flat

class Speed(val x: Float, val y: Float) {
    operator fun plus(other: Speed) = Speed(x + other.x, y + other.y)
}
