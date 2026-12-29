@file:OptIn(ExperimentalForeignApi::class, NativeRuntimeApi::class, ObsoleteWorkersApi::class)
package output

import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlinx.cinterop.*
import platform.posix.*

const val COUNT = 40

fun read(input: Int): String = memScoped {
    val buffer = allocArray<ByteVar>(4096)
    var text = ByteArray(0)
    while (text.count { it == '\n'.code.toByte() } < COUNT) text += buffer.readBytes(read(input, buffer, 4096u).toInt())
    text.decodeToString()
}

fun main() {
    val original = dup(1)
    val input = memScoped {
        val ends = allocArray<IntVar>(2)
        openPipe(ends)
        redirect(ends[1])
        ends[0]
    }
    val text = "\u00e9\u4e2d-" + "x".repeat(5000)
    val printing = Worker.start().execute(TransferMode.SAFE, { text }) { for (index in 0..<COUNT) println("$it$index") }
    val garbage = List(100_000) { "$it" }
    GC.collect()
    val lines = read(input).lines().map { it.trimEnd('\r') }
    printing.result
    redirect(original)
    puts("${garbage.last()} ${lines == List(COUNT) { "$text$it" } + ""}")
    fflush(stdout)
}
