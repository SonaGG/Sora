@file:OptIn(kotlin.contracts.ExperimentalContracts::class, kotlin.experimental.ExperimentalNativeApi::class)

package promotion

import kotlin.contracts.contract
import kotlin.native.identityHashCode

private val log = ArrayList<String>()
private val kept = ArrayList<Any>()

private fun note(text: String): Boolean = log.add(text)

fun sumOfBoth(early: Early, factor: Int): Int {
    var total = early.before
    for (step in 0..<factor) total += early.after * step + 1
    return total
}

private fun area(spot: Spot, count: Int): Int {
    var total = 0
    for (step in 0..<count) total += if (step % 3 == 0) spot.x * step else spot.y - step
    return total
}

private fun plain(): Int = (1..200).sumOf { area(Spot(it, it + 1), 5) + area(Spot(it, 2), it % 4) }

private fun late(spot: Spot?, isRead: Boolean): Int {
    note("entered")
    return if (isRead) spot!!.x + spot.y else -1
}

private fun gentle(spot: Spot?, other: Int): Int {
    note("gentle $other")
    return (spot?.x ?: other) + (spot?.y ?: 1)
}

private fun isThere(spot: Spot?, isExpected: Boolean): Boolean {
    contract { returns(true) implies (spot != null) }
    return isExpected
}

private fun trusting(spot: Spot?, isExpected: Boolean, depth: Int): Int {
    if (depth % 2 == 0) note("trusting $isExpected")
    if (depth > 0) return trusting(spot, isExpected, depth - 1) + trusting(spot, isExpected, depth - 2)
    return if (isThere(spot, isExpected)) spot.x * 10 + spot.y else 0
}

private fun expecting(spot: Spot?, isExpected: Boolean): Int {
    note("expecting $isExpected")
    return if (isThere(spot, isExpected)) spot.x * 10 + spot.y else 0
}

private fun trusted(): List<Int> {
    val spots = listOf(null, Spot(5, 6))
    return spots.indices.map { trusting(spots[it], it > 0, 3) } + trusting(Spot(7, 8), true, 2) + expecting(null, false) + expecting(Spot(9, 1), true)
}

private fun missing(): String {
    val failure = runCatching { late(null, true) }.exceptionOrNull()
    val values = listOf(late(null, false), late(Spot(3, 4), true), gentle(null, 7), gentle(Spot(1, 2), 8)) + trusted()
    return "${failure is NullPointerException} $values $log"
}

private fun turn(dial: Dial, change: () -> Unit): Int {
    val before = dial.position
    change()
    return before * 1000 + dial.position * 10 + dial.limit
}

private fun turned(): String {
    val dial = Dial(1, 9)
    return "${turn(dial) { dial.position = 5 }} ${turn(Dial(2, 8)) { note("still") }}"
}

private fun isSame(first: Spot, second: Any, count: Int): Boolean {
    var total = 0
    for (step in 0..count) total += first.x + step
    return first === second && total > 0
}

private fun isCode(spot: Spot, code: Int): Boolean {
    note("code ${spot.x}")
    return spot.identityHashCode() == code
}

private fun coded(): Boolean {
    val spot = Spot(2, 2)
    return isCode(spot, spot.identityHashCode()) && !isCode(Spot(2, 2), 0)
}

private fun keeps(spot: Spot, count: Int): Int {
    if (count % 50 == 0) kept += spot
    var total = 0
    for (step in 0..<count % 5) total += spot.x + spot.y * step
    return total
}

private fun refuse(refusal: Refusal, limit: Int): Int {
    note("weight ${refusal.weight}")
    if (refusal.code > limit) throw refusal
    return refusal.code
}

private fun refused(code: Int): String {
    val refusal = Refusal(code, code * 3)
    return try {
        "passed ${refuse(refusal, 5)}"
    } catch (failure: Refusal) {
        "${failure.message} ${failure.weight} ${failure === refusal}"
    }
}

private fun measured(spot: Spot, limit: Int): Int {
    if (spot.x > limit) throw IllegalArgumentException("${spot.x} over $limit")
    return limit - spot.x + spot.y
}

private fun guarded(value: Int): Int = try {
    measured(Spot(value, 1), 3) + measured(Spot(value + 1, 2), 3)
} catch (failure: IllegalArgumentException) {
    -checkNotNull(failure.message).length
}

private fun descend(spot: Spot, depth: Int): Long {
    if (depth == 0) return spot.x.toLong() * 31 + spot.y
    val total = descend(Spot(spot.y, spot.x + depth), depth - 1)
    return if (depth % 2 == 0) total + descend(spot, depth / 2 - 1) else total - spot.y
}

private fun ping(spot: Spot, depth: Int): Int = if (depth <= 0) spot.x else pong(Spot(spot.x + 1, spot.y * 2 % 97), depth - 1) + spot.y

private fun pong(spot: Spot, depth: Int): Int = if (depth <= 0) spot.y else ping(spot, depth - 2) * 3 % 1009 + ping(Spot(spot.y, spot.x), depth - 3)

private fun isDisc(figure: Any, tag: Int): Boolean {
    contract { returns(true) implies (figure is Disc) }
    return tag == 1
}

private fun tagged(figure: Any, tag: Int): Double {
    note("tag $tag")
    return if (isDisc(figure, tag)) figure.radius * 2 else tag.toDouble()
}

private fun isRound(figure: Figure, tag: Int): Boolean {
    contract { returns(true) implies (figure is Disc) }
    return tag == 1
}

private fun keptSlab(): Slab {
    val slab = Slab(1, 2, 3, 4)
    kept += slab
    return slab
}

private fun rounded(figure: Figure, tag: Int): Double {
    note("round $tag")
    return if (isRound(figure, tag)) figure.radius * 2 else tag.toDouble()
}

private fun volume(figure: Figure, factor: Int): Double = when (figure) {
    is Disc -> figure.radius * figure.radius * factor
    is Slab -> figure.width.toDouble() * figure.height * figure.depth + figure.layers * factor
}

private fun onlySlabs(figure: Figure, factor: Int): Double {
    var total = 0.0
    for (step in 0..factor) total += if (figure is Disc) figure.radius else if (figure is Slab) (figure.width + figure.layers).toDouble() else -1.0
    return total
}

private fun widest(wide: Wide, count: Int): Double {
    var total = wide.c
    for (step in 0..<count) total += if (wide.d) wide.a.toDouble() else wide.b.toDouble() + wide.e
    return total
}

private fun widthOf(wide: Wide, count: Int): Double {
    var total = 0.0
    for (step in 0..<count) total += if (wide.d) wide.c else wide.e.toDouble() + step
    return total
}

private fun moved(spot: Spot = Spot(4, 6), dx: Int = spot.x, other: Spot = Spot(dx, spot.y)): Int {
    var total = dx
    for (step in 1..3) total += spot.x * step + other.y - other.x
    return total
}

private fun applied(rule: Rule, count: Int): Int = (1..count).sumOf { rule.apply(Spot(it, it % 5), it % 7) }

private fun both(action: (Spot, Int) -> Int): Int = action(Spot(2, 3), 6) + action(Spot(5, 7), 4)

private fun loops(count: Int): Long {
    var total = 0L
    var last = Spot(0, 0)
    for (step in 1..count) {
        val next = Spot(step, last.x)
        total += area(next, 4) + keeps(last, step)
        if (step % 3 != 0) last = next
    }
    return total
}

private fun carried(count: Int): String {
    var last = Tag(0)
    last.label = "first"
    var previous = last
    var step = 0
    do {
        val next = Tag(last.number + step)
        previous = last
        last = next
        step++
    } while (step < count)
    return "${last.number} ${previous.isLabelled}"
}

fun main() {
    println(plain())
    println(missing())
    println(turned())
    println(Early(3).describe())
    val spot = Spot(1, 1)
    println("${isSame(spot, spot, 3)} ${isSame(Spot(1, 1), spot, 3)} ${coded()}")
    println("${loops(20_000)} ${kept.size} ${kept.sumOf { (it as Spot).x }}")
    println("${refused(3)}, ${refused(9)}")
    println("${guarded(1)} ${guarded(3)} ${guarded(4)}")
    println("${descend(Spot(1, 2), 40)} ${ping(Spot(1, 2), 20)}")
    println("${tagged("text", 0)} ${tagged(Disc(1.5), 1)} ${tagged(keptSlab(), 2)} ${rounded(Disc(2.5), 1)} ${rounded(keptSlab(), 2)}")
    println("${volume(Disc(2.0), 3)} ${volume(keptSlab(), 3)} ${onlySlabs(keptSlab(), 3)}")
    println("${widest(Wide(1, 2, 0.5, true, 3), 4)} ${widest(Wide(4, 5, 1.5, false, 6), 4)} ${widthOf(Wide(1, 2, 0.5, true, 3), 4)} ${widthOf(Wide(7, 8, 2.5, false, 9), 4)}")
    println("${moved()} ${moved(Spot(1, 2))} ${moved(dx = 9)} ${moved(Spot(3, 1), 2, Spot(8, 9))}")
    println("${applied(Adding(3), 50)} ${applied(Scaling, 50)} ${applied(Mixing(1), 50)} ${Adding(2).apply(Spot(3, 4), 5)}")
    println("${both(::area)} ${both(Scaling::apply)} ${both(Adding(1)::apply)}")
    println(carried(10))
    println(log.size)
}
