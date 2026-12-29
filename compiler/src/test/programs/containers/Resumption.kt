package containers

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext

class Resumption : Continuation<Unit> {
    override val context get() = EmptyCoroutineContext

    override fun resumeWith(result: Result<Unit>) = result.getOrThrow()
}
