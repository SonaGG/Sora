package rejected.classes

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned
import rejected.Handle

@Owned
class Wrong : Reader {
    override fun read(handle: Handle) = handle.close()

    @Exclusive
    override fun next(@Borrowed handle: Handle) = Unit
}
