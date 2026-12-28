@file:OptIn(ObsoleteWorkersApi::class)

package threadlocals

import kotlin.concurrent.Volatile
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.ThreadLocal
import kotlin.native.concurrent.TransferMode
import kotlin.native.concurrent.Worker

@ThreadLocal
var counter = 5

@ThreadLocal
val names = mutableListOf("first")

@Volatile
var shared = "none"

fun work(rounds: Int): String {
    repeat(rounds) {
        counter++
        Session.requests += 2
        if (it % 100 == 0) names += "item $it"
    }
    shared = "written"
    return "$counter ${names.size} ${names.last()} ${Session.requests} ${Session.label} ${Session.Limits.maximum}"
}

fun attempt(action: () -> String) {
    repeat(2) {
        try {
            println(action())
        } catch (error: Throwable) {
            println("${error is Error} ${error.message}, ${error.cause?.message}")
        }
    }
}

fun main() {
    val workers = List(3) { Worker.start() }
    val results = workers.mapIndexed { index, worker -> worker.execute(TransferMode.SAFE, { (index + 1) * 1000 }, ::work) }
    results.forEach { println(it.result) }
    println("$counter $names ${Session.requests} $shared")
    println(work(10))
    workers.forEach { it.requestTermination().result }
    attempt { broken }
    attempt { unreached }
    attempt { sibling }
    attempt { BrokenSession.label }
}
