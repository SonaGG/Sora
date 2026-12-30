@file:OptIn(kotlin.native.concurrent.ObsoleteWorkersApi::class)

package tearing

import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker

fun main() {
    val cell = Cell(Pair(0, 0))
    val writers = List(2) { Worker.start() }
    val written = writers.mapIndexed { index, worker ->
        worker.execute(TransferMode.SAFE, { cell to index }) { (target, start) -> repeat(200_000) { target.pair = Pair(it * 2 + start, it * 2 + start) } }
    }
    var torn = 0
    repeat(200_000) {
        val pair = cell.pair
        if (pair.left != pair.right) torn++
    }
    written.forEach { it.result }
    writers.forEach { it.requestTermination().result }
    println("torn $torn")
}
