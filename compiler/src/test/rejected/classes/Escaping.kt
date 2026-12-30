package rejected.classes

import gg.sona.sora.Owned

@Owned
class Escaping : AutoCloseable {
    init {
        registered = this
    }

    fun escape() {
        registered = this
    }

    override fun close() = Unit
}
