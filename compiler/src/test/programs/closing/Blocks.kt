package closing

import gg.sona.sora.*

fun ends() {
    val first = Part("first")
    val second = Part("second")
    println(first.length + second.length)
}

fun returnsEarly(isEarly: Boolean): Int {
    val outer = Part("outer")
    if (isEarly) return outer.length
    val inner = Part("inner")
    return inner.length * 2
}

fun loops() {
    for (index in 0..4) {
        val part = Part("loop $index")
        if (index == 1) continue
        if (index == 3) break
        println(part.name)
    }
    var count = 0
    while (count < 2) {
        val part = Part("while $count")
        count++
        println(part.length)
    }
    for (name in listOf("a", "b")) {
        val part = Part(name)
        println("in ${part.name}")
    }
}

fun nests() {
    val outer = Part("nest")
    run {
        val inner = Part("run")
        println(inner.name + outer.name)
    }
    listOf(1, 2).forEach {
        val inner = Part("each $it")
        if (it == 1) return@forEach
        println(inner.name)
    }
    println("after")
}

fun value(): String {
    val length = run {
        val part = Part("value")
        part.length
    }
    val text = if (length > 3) {
        val part = Part("branch")
        part.name
    } else "none"
    return "$length $text"
}
