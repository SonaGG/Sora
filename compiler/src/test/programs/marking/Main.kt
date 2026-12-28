@file:OptIn(ObsoleteWorkersApi::class)

package marking

import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker

fun grow(seed: Int): Int {
    val forest = Forest(2500, seed)
    forest.change(20_000)
    return forest.count()
}

fun main() {
    val workers = List(4) { Worker.start() }
    val counts = workers.mapIndexed { index, worker -> worker.execute(TransferMode.SAFE, { index + 1 }, ::grow) }
    println(counts.map { it.result })
    workers.forEach { it.requestTermination().result }
}
