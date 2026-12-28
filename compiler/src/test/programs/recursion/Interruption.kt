@file:OptIn(ObsoleteWorkersApi::class, NativeRuntimeApi::class)

package recursion

import kotlin.native.concurrent.Future
import kotlin.native.concurrent.FutureState
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

fun isInterruptible(): Boolean {
    val worker = Worker.start()
    val forward = Forward().also { it.next = Backward(it) }
    val result: Future<Int> = worker.execute(TransferMode.SAFE, { forward }) { step ->
        Step.isStarted = true
        step.advance(60)
    }
    while (!Step.isStarted) Unit
    GC.collect()
    val isRunning = result.state == FutureState.SCHEDULED
    Step.isCancelled = true
    result.result
    worker.requestTermination().result
    return isRunning
}
