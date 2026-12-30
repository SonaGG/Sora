package closing

import gg.sona.sora.*

fun takes(@Consumes part: Part) = println("takes ${part.name}")

fun moves(isMoved: Boolean) {
    val part = Part("maybe $isMoved")
    if (isMoved) takes(part)
    println("moved $isMoved")
}

fun replaces() {
    var part = Part("old")
    println(part.name)
    part = Part("new")
    println(part.name)
    for (index in 0..1) part = Part("again $index")
    println(part.name)
}

fun fills(isFilled: Boolean) {
    val part: Part?
    if (isFilled) part = Part("filled") else part = null
    println("filled $isFilled ${part?.name}")
}

fun nulls(name: String?) {
    val part = if (name == null) null else Part(name)
    println(part?.length)
}

fun elvis(@Consumes part: Part?) {
    val present = part ?: return println("absent")
    println("has ${present.name}")
}

fun uses() {
    val used = Part("used")
    used.use { println("using ${it.name}") }
    println("after use")
    val given = Part("given")
    given.let { takes(it) }
    val kept = Part("kept")
    kept.let { println("lets ${it.name}") }
    val pair = Pair(Part("left"), Part("right"))
    println(pair.first.name)
}

fun kinds() {
    val shape: Shape = Circle(3)
    val ticket = Ticket(7)
    println(ticket.number)
    val shared = Arc(Part("shared"))
    val other = shared.clone()
    println(other.value.name)
}

fun borrows() {
    val part = Part("lent")
    val name = part.name
    lend(part)
    println(name)
}

private fun lend(@Borrowed part: Part) = println("lends ${part.name}")
