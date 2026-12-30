package flat

class Runner(place: Place, name: String, val label: Label) : Mover(place, name) {
    var steps = 0L
    val home = place * 2f
}
