@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package simd

import kotlin.coroutines.*
import kotlinx.cinterop.*

fun make(i: Int) = vectorOf(i, i + 1, i + 2, i + 3)
fun <T> id(x: T): T = x
val top = vectorOf(1f, 2f, 3f, 4f)
fun nullable(b: Boolean): Vector128? = if (b) make(9) else null

suspend fun shifted(vector: Vector128): Vector128 {
    val doubled = make(vector.getIntAt(0) * 2)
    val offset = suspendCoroutine { waiting = it }
    return make(doubled.getIntAt(1) + vector.getIntAt(3) + offset)
}

var waiting: Continuation<Int>? = null

fun main() {
    val f = vectorOf(1.5f, -2f, 0f, Float.NaN)
    val i = vectorOf(1, -2, 0, Int.MIN_VALUE)
    println(f); println(i); println(top)
    for (k in 0..3) println("${f.getFloatAt(k)} ${i.getIntAt(k)} ${f.getIntAt(k)} ${i.getUIntAt(k)}")
    for (k in 0..1) println("${i.getLongAt(k)} ${i.getULongAt(k)} ${f.getDoubleAt(k)}")
    for (k in 0..15) print("${i.getByteAt(k)} ${i.getUByteAt(k)} ")
    println()
    println(i == make(1)); println(make(1) == make(1)); println(make(1).hashCode())
    val any: Any = i
    println(any is Vector128); println(any == vectorOf(1, -2, 0, Int.MIN_VALUE)); println(any.toString()); println(any::class.simpleName)
    val list = List(5) { make(it) }
    println(list); println(id(list[2])); println((list[3] as Any).hashCode())
    val h = Holder(make(5), 3); h.v = make(h.v.getIntAt(3)); println(h.v); println(h.n)
    println(nullable(true)); println(nullable(false))
    val fn = { v: Vector128, w: Vector128 -> v == w }
    println(fn(make(2), make(2)))
    memScoped {
        val a = alloc<Vector128Var>()
        a.value = make(7); println(a.value)
        val arr = allocArray<Vector128Var>(4)
        for (k in 0..3) arr[k].value = make(k * 10)
        println(arr[2].value.getIntAt(1)); println(sizeOf<Vector128Var>()); println(alignOf<Vector128Var>())
        println(arr.toLong() % 16)
    }
    try { println(i.getIntAt(id(4))) } catch (e: Throwable) { println(e) }
    suspend { shifted(make(3)) }.startCoroutine(Continuation(EmptyCoroutineContext) { println(it) })
    waiting?.resume(100)
}
