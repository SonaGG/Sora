package tuples

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine

object Machine {
    private var pending: Continuation<Vector>? = null

    fun run(block: suspend () -> Vector): Vector {
        var result: Vector? = null
        block.startCoroutine(Continuation(EmptyCoroutineContext) { result = it.getOrThrow() })
        var steps = 0f
        while (result == null) pending!!.also { pending = null }.resume(Vector(++steps))
        return result
    }

    suspend fun next(): Vector = suspendCoroutine { pending = it }
}
