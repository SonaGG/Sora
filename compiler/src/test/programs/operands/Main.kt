package operands

import kotlin.reflect.KProperty

operator fun String.getValue(owner: Any?, property: KProperty<*>) = "$this ${property.name}"

fun <A : Double, B : Double?> areEqual(first: A, second: B) = first == second

fun <A : Float> isBelow(first: A, second: Float) = first < second

fun remainder(first: Double, second: Double) = first % second

fun remainder(first: Float, second: Float) = first % second

@Suppress("UNCHECKED_CAST")
fun <T> forged(): T = "forged" as T

fun choose(first: Any?, second: Any?) = if (first is Double && second is Double) first == second else null!!

fun main() {
    println(areEqual(0.0, -0.0))
    println(areEqual(Double.NaN, Double.NaN))
    println(areEqual(1.0, null))
    println(isBelow(1.0f, 2.0f))
    println(remainder(7.5, -2.0))
    println(remainder(-7.5f, 2.0f))
    println(remainder(1.0, 0.0))
    println(choose(-0.0, 0.0))
    val share = Amount(10).Share(3)
    println(share.amount.units + share.rest)
    val local by "named"
    println(local)
    var text: String? = "text"
    text = null
    println(if (text != null) text.length else text?.length)
    try {
        println(forged<Nothing>())
    } catch (failure: Exception) {
        println(failure::class.simpleName)
    }
    @Suppress("UNCHECKED_CAST")
    try {
        println((ClosedSink() as Sink<String>).accept("open"))
    } catch (failure: ClassCastException) {
        println("closed")
    }
}
