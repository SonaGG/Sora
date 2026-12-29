@file:OptIn(ObsoleteWorkersApi::class, NativeRuntimeApi::class)
package waiting

import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlin.system.exitProcess
import platform.posix.usleep

fun main() {
    repeat(2) { Worker.start().execute(TransferMode.SAFE, { }) { readlnOrNull() } }
    usleep(100_000u)
    GC.collect()
    println(List(100_000) { "$it" }.last())
    exitProcess(0)
}
