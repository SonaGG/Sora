package reference

import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Texture(val id: Int) : AutoCloseable {
    var uses = 0
        private set

    @Exclusive
    fun use() { uses++ }

    override fun close() = println("closed $id")
}
