package suspensions

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.Continuation
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext

class Counting : AbstractCoroutineContextElement(ContinuationInterceptor), ContinuationInterceptor {
    var intercepted = 0
    var resumed = 0
    var released = 0

    override fun <T> interceptContinuation(continuation: Continuation<T>): Continuation<T> {
        intercepted++
        return object : Continuation<T> {
            override val context: CoroutineContext get() = continuation.context

            override fun resumeWith(result: Result<T>) {
                resumed++
                continuation.resumeWith(result)
            }
        }
    }

    override fun releaseInterceptedContinuation(continuation: Continuation<*>) {
        released++
    }
}
