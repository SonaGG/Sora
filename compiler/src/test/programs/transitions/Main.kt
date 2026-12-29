@file:OptIn(ExperimentalForeignApi::class, ObsoleteWorkersApi::class)

package transitions

import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.srand
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker

fun chain(length: Int): Link? {
    var link: Link? = null
    for (value in 1..length) link = Link(value, link)
    return link
}

fun hold(rounds: Int): Long {
    var total = 0L
    for (round in 1..rounds) {
        val first = Link(round, null)
        val second = Link(round * 2, first)
        val third = Link(round * 3, second)
        val fourth = chain(4)!!
        srand(round.toUInt())
        total += first.sum() + second.sum() + third.sum() + fourth.sum()
        srand(round.toUInt())
        total += fourth.value + third.value + second.value + first.value
    }
    return total
}

fun main() {
    val workers = List(4) { Worker.start() }
    val totals = workers.map { worker -> worker.execute(TransferMode.SAFE, { 2_000 }, ::hold) }
    println(totals.map { it.result })
    workers.forEach { it.requestTermination().result }
}
