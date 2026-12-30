package closing

import gg.sona.sora.*

@Owned
value class Ticket(val number: Int) : AutoCloseable {
    override fun close() = println("close ticket $number")
}
