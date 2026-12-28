package traces

fun main() {
    report { throwsInside(listOf(Account(1), Account(5))) }
    report { wrapped() }
    report { intArrayOf(1, 2)[at(3)] }
    report { "text" as Any as Int }
    report { recursive(2) }
    report { Outer().run() }
    report { Outer.failing }
    report { sorted }
    val same = runCatching { wrapped() }.exceptionOrNull()!!
    println(same.stackTraceToString() == same.stackTraceToString())
}

inline fun report(action: () -> Any?) {
    try {
        action()
    } catch (failure: Throwable) {
        print(failure.stackTraceToString())
    }
}

val sorted by lazy { listOf(3, 2, 1).sortedWith { left, right -> if (left == 1 || right == 1) throw IllegalArgumentException("one") else left - right } }

fun at(index: Int): Int = index

fun throwsInside(accounts: List<Account>): Int {
    var sum = 0
    accounts.forEach { sum += it.open() }
    return sum
}

fun wrapped() {
    try {
        Failing()
    } catch (failure: IllegalStateException) {
        throw RuntimeException("wrapped", failure).also { it.addSuppressed(Error("suppressed")) }
    }
}

fun recursive(depth: Int): Int {
    if (depth == 0) throw Error("deep")
    val rest = recursive(depth - 1)
    return rest * depth + 1
}
