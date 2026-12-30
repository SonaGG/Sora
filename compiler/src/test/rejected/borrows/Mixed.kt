package rejected.borrows

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import rejected.Handle

@Borrowed
class Mixed(@Borrowed private val handle: Handle, @Exclusive private val other: Handle) {
    @Exclusive
    fun write() {
        other.write()
        handle.write()
    }

    fun writeShared() = other.write()
}
