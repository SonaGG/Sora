package manual

import gg.sona.sora.Owned

@Owned
abstract class Shape(val name: String) : AutoCloseable {
    abstract val area: Double

    override fun close() = Tally.add(name.length)
}
