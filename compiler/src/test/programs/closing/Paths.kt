package closing

import gg.sona.sora.*

fun paths() {
    for (kind in 0..2) chooses(kind)
    println(orElse("given") + orElse(null))
    chosen(true)
    chosen(false)
    safely(true)
    safely(false)
    for (kind in 0..2) println(results(kind))
    swallows("12")
    swallows("text")
    labels(2)
    initializes()
    println(Holder(Part("held")).length)
}

private fun chooses(kind: Int) {
    val part = Part("kind $kind")
    when (kind) {
        0 -> part.close()
        1 -> takes(part)
        else -> println(kind)
    }
}

private fun orElse(other: String?): Int {
    val part = Part("else $other")
    return other?.length ?: part.finish()
}

private fun chosen(isFirst: Boolean) {
    val first = Part("first")
    val second = Part("second")
    val chosen = if (isFirst) first else second
    println("chose ${chosen.name}")
}

private fun safely(isPresent: Boolean) {
    val part = if (isPresent) Part("safe") else null
    if (isPresent) part?.close()
}

private fun results(kind: Int): Int {
    val part = Part("result $kind")
    return when (kind) {
        0 -> part.finish()
        1 -> 1
        else -> 2.also { part.close() }
    }
}

private fun swallows(name: String) {
    try {
        Part("outer").use {
            val lost = Part(name)
            println(name.toInt())
            lost.close()
        }
    } catch (failure: NumberFormatException) {
        println("ignored")
    }
}

private fun labels(count: Int) {
    outer@ for (row in 0..<count) {
        val part = Part("row $row")
        for (column in 0..<count) if (column == row) continue@outer
        part.close()
    }
}

private fun initializes() {
    val part: Part
    if (Part("condition").use { it.length } > 3) part = Part("long") else part = Part("short")
    println(part.name)
}
