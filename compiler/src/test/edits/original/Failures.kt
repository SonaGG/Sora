package edits

fun fail(depth: Int) {
    if (depth == 0) throw IllegalStateException("stopped")
    fail(depth - 1)
}
