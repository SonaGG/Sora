package rejected.tricky

import gg.sona.sora.Owned

@Owned
class Outer : AutoCloseable {
    var changes = 0
    private val callback: () -> Unit = { println(changes) }

    inner class Inner {
        fun read() = changes
    }

    fun inner(): Any = Inner()

    fun itself(): Outer = this

    fun call() = callback()

    override fun close() = Unit
}
