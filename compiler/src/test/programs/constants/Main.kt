package constants

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.math.pow

fun interface Action : suspend () -> Unit

const val MARK = "$"

fun price(): String = "12${3}$MARK${'x'}${true}${null}"

fun indented(): String = """
    first
      second $MARK
    """.trimIndent()

fun margined(): String = """
    |first
    |  second
    """.trimMargin()

fun hashed(): String = """
    #first
    """.trimMargin("#")

fun start(block: (Continuation<String>) -> Any?) {
    @Suppress("UNCHECKED_CAST")
    (block as suspend () -> String).startCoroutine(Continuation(EmptyCoroutineContext) { println(it.getOrThrow()) })
}

fun main() {
    println(price() === price())
    println(price())
    println(indented() === indented())
    println(indented())
    println(margined())
    println(hashed())
    println(Side.LEFT.name)
    println(Side.RIGHT)
    println(shared())
    println(plain())
    println("${Shown().text} ${Shown().own()}")
    println("${Float.NaN.pow(0f)} ${Double.NaN.pow(0.0)}")
    println(Bounded(Bounded(Bounded(4))))
    start { "started" }
    val action = Action(suspend { println("acted") })
    println(action == action)
    action.startCoroutine(Continuation(EmptyCoroutineContext) { println(it) })
}
