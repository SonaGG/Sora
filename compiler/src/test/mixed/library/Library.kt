package mixed.library

inline fun repeated(times: Int, action: (Int) -> Unit): Int {
    var calls = 0
    for (index in 0..<times) {
        action(index)
        calls++
    }
    return calls
}

inline fun postponed(crossinline action: (Int) -> Unit): () -> Int {
    var calls = 0
    return {
        action(calls)
        ++calls
    }
}

inline fun kept(noinline action: () -> Unit): List<() -> Unit> {
    var calls = 0
    return listOf(action, { calls += 3; println("kept $calls") })
}

fun called(action: (Int) -> Int): Int {
    var last = 0
    val run = { last = action(last) }
    run()
    run()
    return last
}

fun accumulator(): (Int) -> Int {
    var sum = 0
    return { value -> sum += value; sum }
}

inline fun outer(first: () -> Unit, crossinline second: () -> Unit): Int = repeated(2) {
    first()
    postponed { second() }()
}
