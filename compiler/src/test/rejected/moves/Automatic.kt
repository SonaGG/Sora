package rejected.moves

import gg.sona.sora.Borrowed
import rejected.Handle

@Borrowed
fun same(@Borrowed handle: Handle): Handle = handle

fun usesAfterBlock(): Int {
    run {
        val inner = Handle("inner")
        val view = same(inner)
        println(view.name)
    }
    val kept = run {
        val inner = Handle("inner")
        same(inner)
    }
    println(kept.name)
    return kept.name.length
}

fun movesInStoredLambda() {
    val handle = Handle("a")
    val action = { handle.close() }
    action()
}

fun movesInBorrowedLambda(@Borrowed run: (() -> Unit) -> Unit) {
    val handle = Handle("a")
    borrowed { handle.close() }
}

fun borrowed(@Borrowed action: () -> Unit) = action()

inline fun sometimes(handle: Handle, isTaken: Boolean, action: () -> Unit) {
    if (isTaken) consume(handle)
    action()
}

fun returnsPart(): Handle {
    val handle = Handle("a")
    return same(handle)
}
