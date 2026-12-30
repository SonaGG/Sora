@file:OptIn(ObsoleteWorkersApi::class)

package workers

import kotlin.concurrent.AtomicInt
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker

class Contention(private val threads: Int) {
    private val evaluations = AtomicInt(0)
    private val arrivals = AtomicInt(0)
    private val sum by lazy {
        evaluations.incrementAndGet()
        List(50) { it }.sum()
    }

    fun read(): Int {
        arrivals.incrementAndGet()
        while (arrivals.value < threads) {}
        return sum
    }

    fun isEvaluatedOnce(workers: List<Worker>): Boolean {
        val sums = workers.map { it.execute(TransferMode.SAFE, { this }) { round -> round.read() } }.map { it.result }
        return evaluations.value == 1 && sums.all { it == 1225 }
    }
}
