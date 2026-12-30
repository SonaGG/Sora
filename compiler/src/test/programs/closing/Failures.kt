package closing

import gg.sona.sora.*

fun fail(text: String): Int = throw Broken(text)

fun failures() {
    attempt { throws() }
    attempt { throwsInCall() }
    attempt { throwsWhileMoving() }
    attempt { throwsInArgument(Part("parameter")) }
    attempt { throwsWhenReplacing() }
    attempt { throwsDirectly() }
    catches()
    finishes()
}

private fun attempt(action: () -> Unit) {
    try {
        action()
    } catch (failure: Broken) {
        println("caught ${failure.message}")
    }
}

private fun throws() {
    val part = Part("thrown")
    println(part.length + fail("call"))
}

private fun throwsInCall() {
    val first = Part("one")
    val second = Part("two")
    takes(first)
    println(second.length + fail("later"))
}

private fun join(@Consumes part: Part, number: Int) = println("${part.name} $number")

private fun throwsWhileMoving() {
    val part = Part("moving")
    join(part, fail("argument"))
}

private fun throwsInArgument(@Consumes part: Part) = println(part.length + fail("body"))

private fun throwsWhenReplacing() {
    var part = Part("kept")
    println(part.name)
    part = Part("replacement ${fail("replacing")}")
    println(part.name)
}

private fun throwsDirectly() {
    val part = Part("direct")
    if (part.length > 2) throw Broken("directly")
}

private fun catches() {
    try {
        val part = Part("inside")
        println(part.length + fail("try"))
    } catch (failure: Broken) {
        println("handles ${failure.message}")
    }
    println("done")
}

private fun finishes() {
    val part = Part("finally")
    try {
        println(part.name)
        return
    } finally {
        println("finishes ${part.length}")
    }
}
