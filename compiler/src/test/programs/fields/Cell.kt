@file:OptIn(ExperimentalAtomicApi::class)
@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package fields

import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.compareAndSetField
import kotlin.concurrent.getAndSetField

class Cell {
    private val current = AtomicReference<Shape>(Circle(1))
    private val counter = AtomicInt(0)
    var plain: Shape = Circle(3)

    @Volatile
    private var compared: Shape = Circle(1)

    @Volatile
    private var exchanged: Shape = Circle(2)

    fun direct(): Int {
        val before = compared.area() + exchanged.area()
        check(this::compared.compareAndSetField(compared, Square(7)))
        val previous = this::exchanged.getAndSetField(Triangle(6))
        return before * 10000 + previous.area() * 1000 + compared.area() + exchanged.area()
    }

    fun exchange(shape: Shape): Shape = current.exchange(shape)

    fun replace(shape: Shape): Shape {
        val previous = current.load()
        check(current.compareAndSet(previous, shape))
        return previous
    }

    fun shape(): Shape = current.load()

    fun count(): Int = counter.addAndFetch(3)
}
