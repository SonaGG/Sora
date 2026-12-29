package captured

import kotlin.coroutines.Continuation
import kotlin.coroutines.CoroutineContext

class Outcome(override val context: CoroutineContext, private val action: (Any?) -> Unit) : Continuation<Any?> {
    override fun resumeWith(result: Result<Any?>) = action(result.getOrThrow())
}
