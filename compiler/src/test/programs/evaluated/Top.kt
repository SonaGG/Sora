package evaluated

private var counter = 0

private fun next() = ++counter

val one = next()
val two = next() * 10 + one
val text = "text"
var changed = Point(7, 8)
val sum = (1..10).sumOf { it * it }
val ratio = 1.0 / 3 + Float.NaN.toDouble().let { if (it.isNaN()) 1.0 else 0.0 }

fun count() = counter
