package closing

import gg.sona.sora.*
import kotlin.coroutines.*

fun lambdas() {
    val action = {
        val part = Part("lambda")
        println(part.name)
    }
    action()
    val lent = Part("captured")
    twice { println("sees ${lent.name}") }
    println(sequence {
        val part = Part("sequence")
        yield(part.length)
        yield(part.length + 1)
    }.toList())
    suspends()
}

private fun twice(@Borrowed action: () -> Unit) {
    action()
    action()
}

private fun suspends() {
    var waiting: Continuation<Unit>? = null
    suspend fun pause() = suspendCoroutine { waiting = it }
    val body: suspend () -> Unit = {
        val part = Part("suspended")
        pause()
        println("resumed ${part.length}")
        pause()
        println("ends")
    }
    body.startCoroutine(Continuation(EmptyCoroutineContext) { println("completes ${it.isSuccess}") })
    println("started")
    waiting?.resume(Unit)
    println("again")
    waiting?.resumeWithException(Broken("cancelled"))
}
