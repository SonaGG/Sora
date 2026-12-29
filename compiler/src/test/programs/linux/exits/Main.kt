@file:OptIn(ExperimentalForeignApi::class, NativeRuntimeApi::class, ObsoleteWorkersApi::class)
package exits

import kotlin.concurrent.AtomicInt
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlin.system.exitProcess
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.staticCFunction
import platform.posix.atexit
import platform.posix.usleep

val step = AtomicInt(0)

fun leave() {
    step.value = 1
    while (step.value != 2) usleep(1_000u)
    GC.collect()
    println(List(1_000) { "left $it" }.last())
}

fun start() {
    atexit(staticCFunction(::leave))
    Worker.start().execute(TransferMode.SAFE, { }) {
        while (step.value != 1) usleep(1_000u)
        GC.collect()
        step.value = 2
    }
}

fun exit(texts: List<String>) {
    println(texts.last())
    exitProcess(texts.size - 3)
}

fun returns() = start()

fun main() {
    start()
    exit(List(3) { "text $it" })
}
