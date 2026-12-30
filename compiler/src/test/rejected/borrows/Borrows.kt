package rejected.borrows

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import rejected.Handle

val names = ArrayList<Any>()
var kept: Any? = null

fun consume(handle: Handle) = handle.close()

fun both(@Exclusive first: Handle, @Borrowed second: Handle) = first.write()

fun swap(@Exclusive first: IntArray, @Exclusive second: IntArray) = Unit

fun visit(@Exclusive handle: Handle, @Borrowed action: () -> Unit) = action()

fun later(action: () -> Unit) = action()

inline fun twice(action: () -> Unit) {
    action()
    action()
}

inline fun closing(handle: Handle) = handle.close()

@Borrowed
fun nameOf(@Borrowed handle: Handle): Handle = handle

fun storesInField(@Borrowed handle: Handle, holder: Holder) {
    holder.any = handle
}

fun storesInGlobal(@Borrowed handle: Handle) {
    kept = handle
}

fun storesInCollection(@Borrowed handle: Handle) {
    names.add(handle)
}

fun returnsIt(@Borrowed handle: Handle): Any = handle

fun writesShared(@Borrowed handle: Handle) = handle.write()

fun setsShared(@Borrowed handle: Handle) {
    handle.writes = 3
}

fun movesIt(@Borrowed handle: Handle) = consume(handle)

fun capturesIt(@Borrowed handle: Handle): () -> String = { handle.name }

fun capturesLater(@Borrowed handle: Handle) = later { println(handle.name) }

fun capturesOwned() {
    val handle = Handle("a")
    later { println(handle.name) }
    handle.close()
}

fun capturesInLocalFunction(@Borrowed handle: Handle) {
    fun show() = println(handle.name)
    show()
}

fun capturesInObject(@Borrowed handle: Handle): Runner = object : Runner {
    override fun run() = println(handle.name)
}

fun passesTwice() {
    val handle = Handle("a")
    both(handle, handle)
    handle.close()
}

fun passesTwiceThroughVariable() {
    val handle = Handle("a")
    val other = nameOf(handle)
    both(handle, other)
    handle.close()
}

fun passesArrayTwice(values: IntArray) = swap(values, values)

fun passesTwiceToLambda(@Exclusive handle: Handle) = visit(handle) { println(handle.name) }

fun borrowAfterMove() {
    val handle = Handle("a")
    val borrowed = nameOf(handle)
    handle.close()
    println(borrowed.name)
}

fun moveWhileBorrowed() {
    val handle = Handle("a")
    val borrowed = nameOf(handle)
    val other = handle
    println(borrowed.name)
    other.close()
}

fun passesToOrdinary(@Borrowed handle: Handle) = println(handle)

fun passesReference(@Borrowed handle: Handle): () -> Unit = handle::write

suspend fun pause() = Unit

suspend fun keepsWhileSuspended(@Borrowed handle: Handle) {
    pause()
    println(handle.name)
}

fun returnsLocal(): Handle = nameOf(Handle("a"))

@Borrowed
fun returnsLocalBorrow(): Handle {
    val handle = Handle("a")
    return nameOf(handle)
}

fun functionValue(@Borrowed handle: Handle, action: (Handle) -> Unit) = action(handle)

fun closesTwiceInlined() {
    val handle = Handle("a")
    twice { handle.close() }
}

fun closesAfterInlined() {
    val handle = Handle("a")
    handle.close()
    closing(handle)
}

fun changesWhileViewed() {
    val handle = Handle("a")
    val view = View(handle)
    handle.write()
    println(view.name())
    handle.close()
}

fun returnsView(): Any {
    val handle = Handle("a")
    val view = View(handle)
    handle.close()
    println(view.name())
    return view
}
