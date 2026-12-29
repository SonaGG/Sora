@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package pointers

import kotlinx.cinterop.*

private class Node(val name: String, val next: Node?)

private fun compare(left: Int, right: Int): Int = left.compareTo(right)

private fun isEven(value: Int): Boolean = value and 1 == 0

private fun visit(data: COpaquePointer?, value: Double) {
    val total = data!!.asStableRef<DoubleArray>().get()
    total[0] += value
    churn(20)
}

private fun churn(count: Int): Int {
    var length = 0
    repeat(count) { length += Array(1000) { index -> "$index" }.last().length }
    return length
}

private fun sum(values: CPointer<IntVar>, count: Int): Long {
    var total = 0L
    for (index in 0..<count) total += values[index]
    return total
}

private fun primitives() = memScoped {
    val byte = alloc<ByteVar>().apply { value = -5 }
    val short = alloc<ShortVar>().apply { value = 1234 }
    val int = alloc<IntVar>().apply { value = 7 }
    val long = alloc<LongVar>().apply { value = Long.MIN_VALUE }
    val float = alloc<FloatVar>().apply { value = 1.5f }
    val double = alloc<DoubleVar>().apply { value = -2.25 }
    val unsigned = alloc<UIntVar>().apply { value = 4000000000u }
    val flag = alloc<BooleanVar>().apply { value = true }
    println("${byte.value} ${short.value} ${int.value} ${long.value} ${float.value} ${double.value} ${unsigned.value} ${flag.value}")
    val pointer = alloc<CPointerVar<IntVar>>()
    println(pointer.value == null)
    pointer.value = int.ptr
    pointer.value!!.pointed.value++
    println(int.value)
    val initialized = alloc<IntVar> { value = 42 }
    println(initialized.value)
    val untyped: Any = initialized
    println((untyped as IntVar).value)
    println(sizeOf<IntVar>() + alignOf<LongVar>() + sizeOf<CPointerVar<ByteVar>>())
}

private fun arrays() = memScoped {
    val values = allocArray<IntVar>(100)
    for (index in 0..<100) values[index] = index * index
    println(sum(values, 100))
    val middle = values + 50
    println(middle!!.pointed.value)
    println(middle.toLong() - values.toLong())
    println(values.reinterpret<ShortVar>()[2])
    val copied = allocArrayOf(1f, 2f, 3f)
    println(copied[2])
    val pointers = allocArray<CPointerVar<IntVar>>(3)
    pointers[0] = values
    pointers[2] = middle
    println(pointers[1] == null && pointers[2] == middle)
}

private fun strings() = memScoped {
    val text = "Grüße, 世界"
    val pointer = text.cstr.getPointer(this)
    println(pointer.toKString())
    println(text.cstr.size)
    println(text.wcstr.getPointer(this).toKStringFromUtf16())
    println(pointer.readBytes(3).toList())
}

private fun pinning() {
    val bytes = ByteArray(16) { it.toByte() }
    bytes.usePinned { pinned ->
        val pointer = pinned.addressOf(4)
        churn(10)
        pointer[0] = 99
        println(pinned.get()[4] + pointer[1])
    }
    val ints = IntArray(10) { it }
    println(memScoped { sum(ints.refTo(5).getPointer(this), 5) })
    try {
        bytes.usePinned { it.addressOf(16) }
    } catch (exception: IndexOutOfBoundsException) {
        println("out of bounds")
    }
}

private fun references() {
    val reference = StableRef.create(Node("first", Node("second", null)))
    churn(10)
    val pointer = reference.asCPointer()
    println(pointer.asStableRef<Node>().get().next!!.name)
    reference.dispose()
}

private fun callbacks() {
    val comparison = staticCFunction(::compare)
    println(comparison(3, 4) + comparison(9, 2) * 10)
    val predicate = staticCFunction(::isEven)
    println("${predicate(4)} ${predicate(5)}")
    val scaled = staticCFunction { value: Float, factor: Double -> value * factor }
    println(scaled(1.5f, 4.0))
    val visitor: CPointer<CFunction<(COpaquePointer?, Double) -> Unit>> = staticCFunction(::visit)
    val total = StableRef.create(DoubleArray(1))
    repeat(10) { visitor(total.asCPointer(), it.toDouble()) }
    println(total.get()[0])
    total.dispose()
}

private fun conversions() {
    println((-1).convert<ULong>())
    println(4294967295u.convert<Long>())
    println(300.convert<Byte>())
    println(200.toUByte().convert<Int>())
    val nothing: CPointer<ByteVar>? = 0L.toCPointer()
    println(nothing)
    println(nothing.toLong())
    println(256L.toCPointer<ByteVar>())
    val boxed: Any = 256L.toCPointer<ByteVar>()!!
    println(boxed == 256L.toCPointer<IntVar>())
    println(listOf(boxed, null).toString().length)
}

fun main() {
    primitives()
    arrays()
    strings()
    pinning()
    references()
    callbacks()
    conversions()
}
