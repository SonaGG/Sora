@file:OptIn(ObsoleteWorkersApi::class, ExperimentalForeignApi::class, ExperimentalNativeApi::class, NativeRuntimeApi::class)

package fields

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.invoke
import kotlinx.cinterop.staticCFunction
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker
import kotlin.native.ref.WeakReference
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

fun describe(value: Any?): String = if (value == null) "nothing" else "$value"

fun attempt(label: String, action: () -> Any?) {
    try {
        println("$label: ${describe(action())}")
    } catch (error: Throwable) {
        println("$label: ${error::class.simpleName}")
    }
}

fun construction() {
    val leaked = Leaking("name")
    println("${Registry.seen} ${leaked.describe()} ${Registry.last === leaked}")
    println(Derived("text").describe())
    println("${First.name} ${First.seen} ${Second.name} ${Second.seen}")
    println(Phase.entries.map { "${it.name}:${it.weight}:${it.seen}" } + Trace.names)
    println("${Early().first} ${Early().second}")
    attempt("failed") { Failing(3) }
    println("${describe(Registry.failed?.before)} ${describe(Registry.failed?.after)} ${Registry.failed?.number}")
}

fun lateness() {
    val holder = Late()
    println(holder.isReady())
    attempt("unset") { holder.value.length }
    holder.value = "set"
    println("${holder.isReady()} ${holder.value.length}")
}

fun atomics() {
    val cell = Cell()
    println(cell.exchange(Circle(2)).area())
    println(cell.replace(Square(3)).area())
    println(cell.shape().area())
    val property = cell::plain
    println(property.get().area())
    property.set(Square(4))
    println("${cell.plain.area()} ${property.get() is Square}")
    println(cell.direct())
    println("${cell.count()} ${cell.count()}")
}

fun pollution() {
    val slot = Slot("text")
    @Suppress("UNCHECKED_CAST")
    (slot as Slot<Any?>).value = 5
    println(describe(slot.value))
    val value: Any? = (slot as Slot<Any?>).value
    println("${value is String} ${value is Int}")
    @Suppress("UNCHECKED_CAST")
    (slot as Slot<Any?>).value = null
    println(describe(slot.value))
}

fun foreign() {
    val cell = Cell()
    val reference = StableRef.create(cell)
    val callback = staticCFunction { data: kotlinx.cinterop.COpaquePointer?, side: Int ->
        val held = data!!.asStableRef<Cell>().get()
        held.plain = Triangle(side)
        held.plain.area()
    }
    println("${callback(reference.asCPointer(), 6)} ${cell.plain.area()} ${cell.plain is Triangle}")
    reference.dispose()
}

fun unheld(): WeakReference<Slot<String>> = WeakReference(Slot("weak"))

fun memory() {
    val held = Slot("held")
    val weak = WeakReference(held)
    val gone = unheld()
    GC.collect()
    println("${weak.get()?.value} ${describe(gone.get())} ${held.value}")
    val worker = Worker.start()
    println(worker.execute(TransferMode.SAFE, { Slot<Shape>(Circle(1)) }) { Slot<Shape>(Square(it.value.area())) }.result.value.area())
    worker.requestTermination().result
}

var waiting: Continuation<Shape>? = null

suspend fun next(): Shape = suspendCoroutine { waiting = it }

suspend fun gather(): Int {
    var current: Shape = Circle(1)
    var last: Shape? = null
    var total = 0
    while (total < 40) {
        total += current.area() + (last?.area() ?: 100 * 0)
        last = current
        current = next()
    }
    return total
}

fun suspension() {
    var result: Shape? = null
    ::gather.startCoroutine(Continuation(EmptyCoroutineContext) { result = Square(it.getOrThrow()) })
    println(describe(result?.area()))
    listOf(Square(2), Triangle(4), Circle(5), Square(3)).forEach { waiting?.resume(it) }
    println(describe(result?.area()))
}

fun statics() {
    println("${Fixed.text} ${Fixed.shape.area()} ${Fixed.changing} ${describe(Fixed.optional)}")
    Fixed.changing = "changed"
    Fixed.optional = Circle(7)
    println("${Fixed.text} ${Fixed.changing} ${Fixed.optional?.area()}")
    println("${Session.shape.area()} ${replaced.area()} ${derived.area()}")
    Session.shape = Square(5)
    replaced = Triangle(10)
    println("${Session.shape.area()} ${replaced.area()}")
    val worker = Worker.start()
    println(worker.execute(TransferMode.SAFE, {}) { Session.shape.area() * 100 + replaced.area() }.result)
    worker.requestTermination().result
}

fun loops() {
    var head: Link? = null
    var previous: Link? = null
    repeat(5) {
        val link = Link(it, if (it % 2 == 0) Circle(it) else Square(it))
        previous?.next = link
        if (head == null) head = link
        previous = link
    }
    var total = 0
    var link = head
    while (link != null) {
        total = total * 7 + link.shape.area() + link.number + (link.next?.shape?.area() ?: -1)
        link = link.next
    }
    println(total)
    var sum = 0
    for (index in 0..<100) {
        val point = Point(index, index * 2)
        sum += point.x * point.y - point.x
    }
    println(sum)
    val world = World(arrayOf(Circle(1), Square(2), Triangle(3), Circle(4)))
    println("${world.total(3)} ${world.steps}")
    println(rebuild(Slot(0), 4))
    val copied = world.shapes.copyOf(5)
    println("${copied.last() == null} ${copied.first()?.area()}")
}

fun rebuild(slot: Slot<Int>, depth: Int): Int {
    if (depth == 0) return slot.value
    slot.value += depth
    return slot.value + rebuild(slot, depth - 1)
}

fun closures() {
    var captured: Shape? = null
    val read = { captured?.area() }
    println(describe(read()))
    captured = Triangle(8)
    println(read())
    captured = null
    println(describe(read()))
}

fun main() {
    construction()
    lateness()
    atomics()
    pollution()
    foreign()
    memory()
    suspension()
    statics()
    loops()
    closures()
}
