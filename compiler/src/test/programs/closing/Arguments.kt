package closing

import gg.sona.sora.*

fun arguments() {
    attempt { join(Part("left"), Part("right ${fail("second")}")) }
    attempt { join(Part("one"), Part("two")) }
    attempt {
        val pair = Pair(Part("first"), broken("constructor"))
        println(pair.first.name)
    }
    attempt { join(choose(true), broken("choice")) }
    attempt { join(Part("outer"), nested(Part("inner"), fail("nested"))) }
    attempt { number(Ticket(5), fail("ticket")) }
    attempt { defaults(Part("default")) }
    attempt { defaults(Part("whole"), 1) }
    attempt {
        val part = Part("inlined")
        inlined(part, fail("inline")) { it.length }
    }
    attempt {
        val part = Part("passed")
        println(inlined(part, 2) { it.length })
    }
    attempt {
        val careful = Careful(Part("careful"))
        println(careful.part.name)
    }
    leaves(null)
    leaves("given")
    breaks()
    moves()
    attempt { slots() }
}

private fun join(@Consumes left: Part, @Consumes right: Part) = println("${left.name} and ${right.name}")

private fun broken(text: String): Part = throw Broken(text)

private fun choose(isFirst: Boolean): Part = if (isFirst) Part("chosen") else Part("other")

private fun nested(@Consumes part: Part, number: Int): Part = Part("${part.name} $number")

private fun number(@Consumes ticket: Ticket, number: Int) = println(ticket.number + number)

private fun defaults(@Consumes part: Part, number: Int = fail("default"), @Consumes other: Part = Part("other $number")) =
    println("${part.name} $number ${other.name}")

private inline fun inlined(@Consumes part: Part, number: Int, action: (Part) -> Int): Int = action(part) + number

private fun leaves(name: String?) {
    join(Part("before $name"), Part(name ?: return))
    println("joined")
}

private fun breaks() {
    for (index in 0..2) join(Part("round $index"), if (index == 1) break else Part("next $index"))
    println("broke")
}

private fun moves() {
    val part = Part("moved")
    join(if (part.length > 3) part else Part("spare"), Part("last"))
}

private fun slots() {
    val slot = Slot(Part("slot"))
    slot.replace("changed", isFailing = false)
    slot.replace("failed", isFailing = true)
}
