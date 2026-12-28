package failures

class Box(val value: Int)

fun constructs() {
    println(Box(1).value)
}

fun divides() {
    println("before")
    println(1 / "".length)
}
