package rejected.classes

import gg.sona.sora.Borrowed
import gg.sona.sora.Owned
import rejected.Handle

@Owned
interface Reader {
    fun read(@Borrowed handle: Handle)

    fun next(@Borrowed handle: Handle)
}
