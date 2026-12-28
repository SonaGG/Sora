package deferral

private val announced = println("impure initialized")

fun touch(): Int = 1

fun use(): Unit = announced
