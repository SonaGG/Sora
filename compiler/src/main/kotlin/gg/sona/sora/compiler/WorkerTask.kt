package gg.sona.sora.compiler

import java.util.concurrent.FutureTask

internal class WorkerTask<T>(private val weight: Long, action: () -> T) : FutureTask<T>(action), Comparable<WorkerTask<*>> {
    override fun compareTo(other: WorkerTask<*>): Int = other.weight.compareTo(weight)
}
