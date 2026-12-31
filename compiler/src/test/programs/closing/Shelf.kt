package closing

import gg.sona.sora.*

@Owned
class Shelf(name: String, count: Int) : AutoCloseable {
    private var first = Part("$name 0")
    var spare: Part? = null
        private set
    private var ticket = Ticket(1)

    init {
        for (index in 1..count) first = Part("$name $index")
        if (count > 2) ticket = Ticket(count)
    }

    @Exclusive
    fun fill(name: String) {
        first = Part(name)
        println("has ${first.name}")
    }

    @Exclusive
    fun keep(@Consumes part: Part?) {
        spare = part
        println("keeps ${spare?.name}")
    }

    @Exclusive
    fun fails(name: String) {
        first = Part("$name ${fail("fills $name")}")
    }

    @Exclusive
    fun renumber(number: Int) {
        ticket = Ticket(number)
    }

    @Exclusive
    fun repeats() = repeat(2) { first = Part("again $it") }

    @Exclusive
    fun wraps() {
        first = Part("around ${first.name}")
    }

    @Exclusive
    fun chooses(isFull: Boolean) {
        if (isFull) spare = Part("chosen")
    }

    override fun close() {
        println("close shelf")
        first.close()
        spare?.close()
        ticket.close()
    }
}
