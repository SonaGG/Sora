@file:OptIn(ExperimentalAtomicApi::class)

package fields

import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

class Cell {
    private val current = AtomicReference<Shape>(Circle(1))
    private val counter = AtomicInt(0)
    var plain: Shape = Circle(3)

    fun exchange(shape: Shape): Shape = current.exchange(shape)

    fun replace(shape: Shape): Shape {
        val previous = current.load()
        check(current.compareAndSet(previous, shape))
        return previous
    }

    fun shape(): Shape = current.load()

    fun count(): Int = counter.addAndFetch(3)
}
