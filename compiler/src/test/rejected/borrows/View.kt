package rejected.borrows

import gg.sona.sora.Borrowed
import rejected.Handle

@Borrowed
class View(@Borrowed private val handle: Handle) {
    fun name() = handle.name
}
