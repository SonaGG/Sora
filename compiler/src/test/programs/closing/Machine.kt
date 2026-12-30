package closing

import gg.sona.sora.*

@Owned
open class Machine(@Consumes val engine: Part, name: String) : AutoCloseable {
    val wheel = Part("$name wheel")
    val ticket = Ticket(name.length)
    val spare: Part?

    init {
        spare = if (name.startsWith("full")) Part("$name spare") else null
        if (name.endsWith("broken")) fail("machine $name")
    }

    constructor(name: String) : this(Part("$name engine"), name) {
        if (name.endsWith("late")) fail("secondary $name")
    }

    override fun close() {
        println("close machine")
        engine.close()
        wheel.close()
        ticket.close()
        spare?.close()
    }
}
