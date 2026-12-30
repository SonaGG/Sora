package ownership

import gg.sona.sora.Owned

@Owned
class Square(val side: Handle) : Shape, AutoCloseable {
    override fun close() = side.close()
}
