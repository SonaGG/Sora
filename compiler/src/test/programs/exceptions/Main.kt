package exceptions

fun risky(value: Int): Int {
    if (value == 1) throw IllegalStateException("one")
    if (value == 2) throw Problem("two", value)
    return value
}

fun attempt(value: Int): String = try {
    "ok ${risky(value)}"
} catch (failure: Problem) {
    "problem ${failure.code} ${failure.message}"
} catch (failure: RuntimeException) {
    "runtime ${failure.message}"
} finally {
    println("finally $value")
}

fun returnsEarly(): Int {
    for (index in 0..5) {
        try {
            if (index == 1) continue
            if (index == 3) return index
            println("body $index")
        } finally {
            println("leaving $index")
        }
    }
    return -1
}

fun nested(): String {
    val log = StringBuilder()
    try {
        try {
            log.append("a")
            risky(1)
            log.append("never")
        } finally {
            log.append("b")
        }
    } catch (failure: IllegalStateException) {
        log.append("c").append(failure.message)
        try {
            throw Problem("again", 7)
        } catch (second: Exception) {
            log.append((second as Problem).code)
        }
    }
    return log.toString()
}

fun replaced(): Int {
    @Suppress("UNREACHABLE_CODE")
    try {
        return risky(1)
    } catch (failure: Exception) {
        return 10
    } finally {
        println("replaced")
    }
}

fun main() {
    for (value in 0..2) println(attempt(value))
    println(returnsEarly())
    println(nested())
    println(replaced())
    var state = 1
    try {
        state = 2
        risky(1)
        state = 3
    } catch (failure: Exception) {
        println("state $state")
    }
    println(runCatching { risky(2) }.isFailure)
    println(runCatching { risky(5) }.getOrNull())
    println(runCatching { "x".toInt() }.exceptionOrNull() is NumberFormatException)
    try {
        val any: Any = "text"
        println(any as Int)
    } catch (failure: ClassCastException) {
        println(failure.message)
    }
    try {
        val missing: String? = if (state == 2) null else "x"
        println(missing!!.length)
    } catch (failure: NullPointerException) {
        println("null")
    }
    try {
        println(state / (state - 2))
    } catch (failure: ArithmeticException) {
        println("zero")
    }
    println(Problem("shown", 1))
    println(Problem("outer", 1, IllegalStateException("inner")).cause)
    var caught = 0
    for (index in 0..<20000) try {
        risky(index and 1)
    } catch (failure: IllegalStateException) {
        caught++
    }
    println(caught)
}
