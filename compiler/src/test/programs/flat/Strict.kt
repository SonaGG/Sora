package flat

class Strict(val a: Int, val b: Int) {
    override fun equals(other: Any?) = this === other

    override fun hashCode() = a
}
