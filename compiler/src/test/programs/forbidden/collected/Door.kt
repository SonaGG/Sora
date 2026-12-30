package forbidden.collected

import gg.sona.sora.Owned

@Owned
class Door(val id: Int) : AutoCloseable {
    override fun close() = Unit
}
