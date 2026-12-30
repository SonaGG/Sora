package rejected.classes

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import rejected.Handle

var registered: Any? = null

fun movesField(@Borrowed holder: Box) = holder.handle.close()

fun replacesField(@Exclusive holder: Box) {
    holder.handle = Handle("a")
}
