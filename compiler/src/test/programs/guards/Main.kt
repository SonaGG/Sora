package guards

fun blend(target: IntArray, start: Int): Int {
    var sum = 0
    for (index in target.indices) {
        if (index == 0) println("first $start")
        target[index] = Palette.at(index + start) + Palette.at(index)
        sum += target[index]
    }
    return sum
}

fun skip(count: Int): Int {
    var sum = 0
    for (index in 0 until count) if (index % 5 == 4) sum += Palette.at(index)
    return sum
}

fun attempts(count: Int): Int {
    var failures = 0
    for (index in 0 until count) {
        try {
            failures += Broken.value
        } catch (failure: Throwable) {
            failures++
            println("$index ${failure::class.simpleName}")
        }
    }
    return failures
}

fun main() {
    val target = IntArray(20)
    println(blend(IntArray(0), 0))
    println(skip(4))
    println(blend(target, 1))
    println(blend(target, 2))
    println(skip(40))
    println(attempts(3))
    println(Cycle)
}
