package edits

fun main() {
    println(total(listOf(3, 1, 2)))
    println(label())
    try {
        fail(2)
    } catch (failure: IllegalStateException) {
        println(failure.stackTraceToString())
    }
}
