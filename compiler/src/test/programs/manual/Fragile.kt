package manual

import gg.sona.sora.Owned

@Owned
class Fragile(private val id: Int) : AutoCloseable {
    init {
        require(id % 3 != 0) { "Refuses $id" }
    }

    override fun close() {
        Tally.add(id)
        check(id % 3 != 1) { "Can not close $id" }
    }
}
