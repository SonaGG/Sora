package helpers

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

open class EmptyContinuation(override val context: CoroutineContext = EmptyCoroutineContext) : Continuation<Any?> {
    override fun resumeWith(result: Result<Any?>) {
        result.getOrThrow()
    }

    companion object : EmptyContinuation()
}

fun <T> handleResultContinuation(consume: (T) -> Unit): Continuation<T> = object : Continuation<T> {
    override val context: CoroutineContext get() = EmptyCoroutineContext

    override fun resumeWith(result: Result<T>) = consume(result.getOrThrow())
}

fun handleExceptionContinuation(consume: (Throwable) -> Unit): Continuation<Any?> = object : Continuation<Any?> {
    override val context: CoroutineContext get() = EmptyCoroutineContext

    override fun resumeWith(result: Result<Any?>) {
        result.exceptionOrNull()?.let(consume)
    }
}

fun <T> runBlocking(block: suspend () -> T): T {
    var outcome: Result<T>? = null
    block.startCoroutine(object : Continuation<T> {
        override val context: CoroutineContext get() = EmptyCoroutineContext

        override fun resumeWith(result: Result<T>) {
            outcome = result
        }
    })
    return checkNotNull(outcome) { "The block did not finish" }.getOrThrow()
}
