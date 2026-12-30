package ownership

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive

@Borrowed
class Cursor(@Exclusive private val handle: Handle) {
    private var position = 0

    @Exclusive
    fun advance(): Int {
        handle.write()
        return ++position
    }
}
