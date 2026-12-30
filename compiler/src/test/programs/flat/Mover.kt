package flat

open class Mover(var place: Place, val name: String) {
    fun step(by: Place) {
        place = (place + by).limited(100f)
    }

    override fun toString() = "$name at $place"
}
