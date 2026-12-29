package suspensions

import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

class Gate(private val period: Int) {
    private val waiting = ArrayDeque<() -> Unit>()
    private var passes = 0
    var suspensions = 0
        private set

    suspend fun <T> pass(value: T): T {
        passes++
        if (passes % period != 0) return value
        return suspendCoroutine { continuation -> hold { continuation.resume(value) } }
    }

    suspend fun size(text: String): Int {
        if (passes++ % period != 0) return text.length
        return suspendCoroutine { continuation -> hold { continuation.resume(text.length) } }
    }

    suspend fun check(value: Int): Int {
        passes++
        if (passes % period != 0) {
            if (value < 0) throw IllegalArgumentException("fast $value")
            return value
        }
        return suspendCoroutine { continuation: Continuation<Int> ->
            hold { if (value < 0) continuation.resumeWithException(IllegalArgumentException("slow $value")) else continuation.resume(value) }
        }
    }

    suspend fun touch() {
        if (passes++ % period != 0) return
        suspendCoroutine<Unit> { continuation -> hold { continuation.resume(Unit) } }
    }

    fun run() {
        while (waiting.isNotEmpty()) waiting.removeFirst()()
    }

    private fun hold(action: () -> Unit) {
        suspensions++
        waiting.addLast(action)
    }
}
