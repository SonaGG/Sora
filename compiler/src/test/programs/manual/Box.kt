package manual

import gg.sona.sora.NativeBuffer
import gg.sona.sora.Owned
import gg.sona.sora.get

@Owned
class Box(side: Int) : Shape("box") {
    private val sides = NativeBuffer(2) { side + it }

    override val area: Double get() = sides[0].toDouble() * sides[1]

    override fun close() {
        sides.close()
        super.close()
    }
}
