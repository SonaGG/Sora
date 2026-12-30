package setup

val events = StringBuilder()

fun note(event: String): String {
    events.append(event).append(' ')
    return event
}

fun report(label: String) {
    println("$label: ${events.trim()}")
    events.clear()
}

fun main() {
    Leaf.value
    report("supertypes first")
    Leaf()
    report("once")
    Program.last
    report("order of the program")
    Touched.touch()
    report("companion function")
    println(Constant.LIMIT + Constant.limit)
    report("constant companion")
    Color.BLUE.paint()
    report("enum")
    Single.name
    report("object")
    println(Plain(3).size)
    report("no statics of its own")
    repeat(2) {
        try {
            Failing()
        } catch (error: Throwable) {
            println("${error::class.simpleName}: ${error.cause?.message}")
        }
    }
    report("failure of a superclass")
}
