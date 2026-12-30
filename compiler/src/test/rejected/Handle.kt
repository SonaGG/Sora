package rejected

import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Handle(val name: String) : AutoCloseable {
    var writes = 0

    @Exclusive
    fun write() {
        writes++
    }

    @Consumes
    fun finish(): String {
        val result = name
        close()
        return result
    }

    override fun close() = println(name)
}
