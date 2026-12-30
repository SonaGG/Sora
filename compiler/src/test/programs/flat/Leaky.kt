package flat

class Leaky(registry: ArrayList<Leaky>, val a: Int) {
    init {
        registry.add(this)
        println("leaked ${registry[0].b}")
    }

    val b: Int = a * 2
}
