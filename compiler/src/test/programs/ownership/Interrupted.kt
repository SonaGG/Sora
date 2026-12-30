package ownership

private fun sizeOf(name: String): Int = if (name.isEmpty()) error("no name") else name.length

private fun insideUse(name: String) = Handle("outer").use { outer ->
    for (round in 0..<2) {
        val inner = Handle("inner $round")
        println("${outer.title} ${sizeOf(name)}")
        inner.close()
    }
}

private fun insideTry(name: String) {
    try {
        val inner = Handle("tried")
        println(sizeOf(name))
        println(inner.finish())
    } finally {
        println("finally")
    }
}

private fun rethrown(name: String) {
    val handle = Handle("kept")
    try {
        if (sizeOf(name) > 3) throw IllegalStateException("too long")
    } catch (failure: IllegalStateException) {
        handle.close()
        throw failure
    }
    handle.finish()
}

fun interrupted() {
    insideUse("abc")
    insideTry("abc")
    rethrown("abc")
    for (name in listOf("", "abcd")) println(runCatching { rethrown(name) }.exceptionOrNull()?.message)
}
