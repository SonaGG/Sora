@file:OptIn(ObsoleteWorkersApi::class)

package vectors

import kotlin.concurrent.AtomicInt
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker

private const val SIZE = 20_000
private const val ROUNDS = 400

private val isFinished = AtomicInt(0)

private fun allocate(): Int {
    var length = 0
    while (isFinished.value == 0) length = IntArray(4).size
    return length
}

fun collecting() {
    val worker = Worker.start()
    val allocation = worker.execute(TransferMode.SAFE, {}) { allocate() }
    var failures = 0
    repeat(ROUNDS) { round ->
        val values = IntArray(SIZE) { it + round }
        val target = FloatArray(SIZE) { it.toFloat() }
        val source = FloatArray(SIZE) { 2f }
        scale(target, source, 0.5f)
        if (total(values) != values.fold(0) { sum, value -> sum + value * value }) failures++
        if (range(values) != (round xor SIZE - 1 + round)) failures++
        for (index in target.indices) if (target[index] != index + 1f) failures++
    }
    isFinished.value = 1
    println("$failures ${allocation.result}")
    worker.requestTermination().result
}
