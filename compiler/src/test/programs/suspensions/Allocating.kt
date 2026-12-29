package suspensions

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext

class Allocating : Continuation<Any?> {
    private var reads = 0

    override val context: CoroutineContext get() = Name(List(20) { "${reads++}" }.last().take(0) + "fresh")

    override fun resumeWith(result: Result<Any?>) = println("allocating ${result.getOrNull()}")
}
