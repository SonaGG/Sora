package ownership

import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class HandlePair(first: Handle, second: Handle) : AutoCloseable {
    var first = first
        private set
    private val second = second
    private var spare: Handle? = null

    val names: String get() = first.name + second.name + (spare?.name ?: "")

    @Exclusive
    fun replaceFirst(next: Handle): Handle {
        val old = first
        first = next
        return old
    }

    @Exclusive
    fun keep(handle: Handle) {
        spare?.close()
        spare = handle
    }

    @Exclusive
    fun writeBoth() {
        first.write()
        second.write(2)
    }

    @Consumes
    fun takeFirst(): Handle {
        second.close()
        spare?.close()
        return first
    }

    override fun close() {
        first.close()
        second.close()
        spare?.close()
    }
}
