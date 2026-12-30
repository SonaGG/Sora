package flat

class Segment(val from: Place, val to: Place) {
    fun middle() = (from + to) * 0.5f
}
