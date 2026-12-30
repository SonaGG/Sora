package rejected.sharing

import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Resource(val counter: Counter) : AutoCloseable {
    @Exclusive
    fun change() {
        counter.value++
    }

    override fun close() = Unit
}
