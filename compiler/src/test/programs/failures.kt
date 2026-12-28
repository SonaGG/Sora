package failures

interface Marker

data class Measure(val value: Double, val ratio: Float)

class Box(val value: Int)

lateinit var missing: String

fun local() {
    class Inside
    println(Inside().hashCode() == 0)
}

fun box(value: Int): Any? = if (value == 0) null else Box(value)

fun castsWrongly() {
    println(box(1) as Marker)
}

fun castsNull() {
    println(box(0) as Box)
}

fun readsTooEarly() {
    println(missing)
}

fun throws() {
    if (box(0) == null) throw IllegalStateException("state ${Box(3).value}")
}

fun divides() {
    println("before")
    println(1 / "".length)
}

fun comparesNumbers() {
    val nan = 0.0 / "".length
    val same = Measure(nan, 1f).equals(Measure(nan, 1f))
    val zeros = Measure(0.0, 1f).equals(Measure(-0.0, 1f))
    throw IllegalStateException("$same $zeros ${Measure(2.5, 1f).hashCode()}")
}
