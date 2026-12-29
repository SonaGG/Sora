package paths

fun skipping(count: Int) {
    for (index in 0..<count) {
        if (index == 1) {
            var wide = 1L
            wide += index
            println(wide)
            continue
        }
        var small: Byte = 3
        small++
        println(small)
    }
}

fun repeating(count: Int) {
    var index = 0
    do {
        index++
        var seen = index * 10
        if (index == 1) {
            var text = "one"
            text += seen
            println(text)
            continue
        }
        var ratio = 0.5
        ratio += index
        seen++
        println(ratio)
    } while (seen < count)
}

fun finishing(count: Int) {
    for (index in 0..<count) {
        try {
            if (index == 1) throw IllegalStateException("failed")
        } catch (failure: IllegalStateException) {
            var message = failure.message
            message += index
            println(message)
        } finally {
            var wide = 5L
            wide += index
            println(wide)
            if (index < 2) continue
        }
        var small: Byte = 7
        small++
        println(small)
    }
}

tailrec fun descending(value: Int): Int {
    if (value > 3) {
        var half = value / 2.0
        half -= 0.5
        return descending(half.toInt())
    }
    var wide = value.toLong()
    wide--
    return if (wide < 0) value else descending(wide.toInt())
}

fun main() {
    skipping(3)
    repeating(25)
    finishing(3)
    println(descending(20))
}
