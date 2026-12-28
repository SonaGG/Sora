package coroutines

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine

class Queue {
    private val pending = ArrayDeque<() -> Unit>()

    suspend fun pause() = suspendCoroutine { continuation -> pending.addLast { continuation.resume(Unit) } }

    suspend fun <T> later(value: T): T = suspendCoroutine { continuation -> pending.addLast { continuation.resume(value) } }

    suspend fun fail(message: String): Int = suspendCoroutine { continuation ->
        pending.addLast { continuation.resumeWithException(IllegalStateException(message)) }
    }

    fun run() {
        while (pending.isNotEmpty()) pending.removeFirst()()
    }

    fun launch(name: String, context: CoroutineContext = EmptyCoroutineContext, block: suspend Queue.() -> Unit) {
        block.startCoroutine(this, object : Continuation<Unit> {
            override val context: CoroutineContext get() = context

            override fun resumeWith(result: Result<Unit>) {
                println("$name finished: ${result.exceptionOrNull()?.message ?: "ok"}")
            }
        })
    }
}
