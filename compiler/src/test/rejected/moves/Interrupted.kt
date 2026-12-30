package rejected.moves

import rejected.Handle

private fun swallows(name: String) {
    try {
        Handle("outer").use {
            val lost = Handle(name)
            println(name.toInt())
            lost.close()
        }
    } catch (failure: NumberFormatException) {
        println("ignored")
    }
}

private fun throwsInside(name: String) = Handle("outer").use {
    val lost = Handle(name)
    if (name.isEmpty()) throw IllegalStateException("no name")
    lost.close()
}
