@file:OptIn(ObsoleteWorkersApi::class, ExperimentalForeignApi::class)

package containers

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.invoke
import kotlinx.cinterop.staticCFunction
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine
import kotlin.coroutines.suspendCoroutine
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker

val shared = mutableListOf<Item>(Apple())

private var waiting: Continuation<Item>? = null

fun boxing() {
    val box = Box<Item>(Apple())
    box::value.set(Berry("boxed"))
    println(box.value.name)
    val open = Box<Item>(Apple())
    reopen(open)
    println(open.value.name)
    val empty = Box<Item?>(null)
    println(empty.value == null)
}

@Suppress("UNCHECKED_CAST")
private fun reopen(box: Box<*>) {
    (box as Box<Any>).value = Berry("open")
}

fun capturing() {
    val list = mutableListOf<Item>(Apple())
    val action = { item: Item -> list.add(item) }
    action(Berry("captured"))
    println(list[1].name)
    var current = mutableListOf<Item>(Apple())
    val replace = { current = mutableListOf(Berry("current")) }
    replace()
    println(current[0].name)
}

fun suspending() {
    val list = mutableListOf<Item>(Apple())
    suspend { list.add(suspendCoroutine { waiting = it }) }.let { step -> suspend { step(); println(list[1].name) } }.startCoroutine(Resumption())
    waiting?.resume(Berry("resumed"))
    println(sequence { yield(Apple()); yieldAll(listOf(Berry("yielded"))) }.map { it.name }.toList())
}

fun calledBack() {
    val list = mutableListOf<Item>(Apple())
    val reference = StableRef.create(list)
    val callback = staticCFunction { pointer: COpaquePointer? -> pointer!!.asStableRef<MutableList<Item>>().get().add(Berry("callback")); Unit }
    callback(reference.asCPointer())
    println(list[1].name)
    reference.dispose()
    val array = arrayOf<Item>(Apple())
    val pinned = StableRef.create(array)
    @Suppress("UNCHECKED_CAST")
    (pinned.asCPointer().asStableRef<Any>().get() as Array<Item>)[0] = Berry("stable")
    println(array[0].name)
    pinned.dispose()
}

fun handedOver() {
    val worker = Worker.start()
    val list = mutableListOf<Item>(Apple())
    val future = worker.execute(TransferMode.SAFE, { list }) { it.add(Berry("worker")); it }
    println("${future.result[1].name} ${list[1].name}")
    worker.requestTermination().result
    shared.add(Berry("shared"))
    println(shared[1].name)
}

fun main() {
    spreading()
    copying()
    filling()
    absence()
    exchanging()
    viewing()
    entries()
    growing()
    rewriting()
    ordering()
    casting()
    merging(5)
    choosing(true)
    println(deepest(nesting(4)))
    implementing()
    mapping()
    collecting()
    boxing()
    capturing()
    suspending()
    calledBack()
    handedOver()
}
