package ownership

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import gg.sona.sora.FlatArray
import gg.sona.sora.get

fun lend(@Borrowed handle: Handle, @Borrowed action: (Handle) -> Unit) {
    action(handle)
    action(handle)
}

fun change(@Exclusive handle: Handle, @Exclusive action: (Handle) -> Unit) = action(handle)

fun changeAgain(@Exclusive handle: Handle, @Exclusive action: (Handle) -> Unit) {
    change(handle, action)
    change(handle) { action(it) }
}

fun lending() {
    val handle = Handle("lent")
    var length = 0
    lend(handle) { length += it.name.length }
    lend(handle, ::show)
    change(handle) { it.write() }
    change(handle, Handle::write)
    changeAgain(handle) {
        val same = it
        same.write()
        lend(same) { reader -> length += reader.writes }
    }
    println("$length ${handle.writes}")
    handle.close()
    println(failingLibraryCalls(listOf("a", "bcd")))
}

fun failingLibraryCalls(@Borrowed names: List<String>): Int {
    val handle = Handle("open")
    val first = names.first { it.length > 1 }
    val sizes = FlatArray(2) { it + first.length }
    handle.write(sizes[1])
    return handle.finish()
}
