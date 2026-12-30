package forbidden.suspending

import gg.sona.sora.NoAllocation
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine

private var waiting: Continuation<Int>? = null

@NoAllocation
private suspend fun next(value: Int): Int = value + suspendCoroutine<Int> { waiting = it }

fun main() {
    val start = suspend { println(next(1) + next(2)) }
    start.startCoroutine(Continuation(EmptyCoroutineContext) { it.getOrThrow() })
    repeat(2) { waiting?.resume(it) }
}
