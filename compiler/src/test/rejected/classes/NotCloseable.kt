package rejected.classes

import gg.sona.sora.Owned

@Owned
class NotCloseable {
    fun close() = Unit
}
