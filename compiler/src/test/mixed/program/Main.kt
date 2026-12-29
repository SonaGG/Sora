package mixed

import mixed.library.Late
import mixed.library.accumulator
import mixed.library.called
import mixed.library.kept
import mixed.library.outer
import mixed.library.postponed
import mixed.library.repeated

fun main() {
    var total = 0
    println("repeated ${repeated(4) { total += it }} $total")
    val later = postponed { total += 10 + it }
    println("postponed ${later()} ${later()} $total")
    kept { total *= 2 }.forEach { it(); it() }
    println("kept $total")
    println("called ${called { total++; it + total }} $total")
    val add = accumulator()
    println("accumulator ${add(3)} ${add(4)} ${accumulator()(5)}")
    var first = 0
    var second = 0
    println("outer ${outer({ first++ }, { second += first })} $first $second")
    val nested = { repeated(3) { index -> postponed { total += index }() } }
    println("nested ${nested()} $total")
    lateness()
}

private fun lateness() {
    val late = object : Late() {}
    println("late ${runCatching { late.name }.exceptionOrNull()?.message} ${late.isNamed}")
    var created = 0
    println("late ${late.named { "name ${++created}" }} ${late.isNamed} $created")
}
