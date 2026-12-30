package ownership

import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Handle(val name: String) : AutoCloseable {
    var writes = 0
        private set

    val title: String get() = "$name:$writes"

    fun describe(): String = "handle $title"

    @Exclusive
    fun write(count: Int = 1) {
        writes += count
    }

    @Consumes
    fun finish(): Int {
        val result = writes
        close()
        return result
    }

    @Consumes
    fun renamed(name: String): Handle {
        val next = Handle(name)
        next.writes = writes
        close()
        return next
    }

    override fun close() {
        println("closes $title")
    }
}
