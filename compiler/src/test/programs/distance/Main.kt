@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.native.concurrent.ObsoleteWorkersApi::class)
package distance

import distant.departures
import distant.distant
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import platform.posix.usleep

fun check(value: Int): Int = if (distant(value) == 0) throw IllegalArgumentException("$value") else distant(value)

fun main() {
    println(check(13))
    try {
        check(-1)
    } catch (failure: IllegalArgumentException) {
        println(failure.message)
    }
    val worker = Worker.start()
    println(worker.execute(TransferMode.SAFE, { 4 }) { distant(it) }.result)
    worker.requestTermination().result
    var waits = 0
    while (departures() == 0 && waits++ < 5000) usleep(1000u)
    println(departures())
}
