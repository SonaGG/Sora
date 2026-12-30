package rejected.borrows

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import rejected.Handle

@Borrowed
class Late(@Borrowed private var handle: Handle) {
    @Exclusive
    fun change(@Borrowed next: Handle) {
        handle = next
    }
}
