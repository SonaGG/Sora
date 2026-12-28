@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package interop

import kotlinx.cinterop.*
import shapes.*

fun visit(data: COpaquePointer?, name: CPointer<ByteVar>?, kind: class_like): Int {
    data!!.asStableRef<MutableList<String>>().get().add("${name?.toKString()}:$kind")
    return kind.ordinal + 1
}

fun values() {
    val mixed = mix(cValue { r = 10u; g = 20u; b = 30u }, cValue { r = 30u; g = 40u; b = 51u })
    println(mixed.useContents { "$r $g $b" })
    println(scale(cValue { x = 1.5f; y = -2f }, 3f).useContents { "$x $y" })
    println(cross(cValue { x = 1.0; y = 2.0; z = 3.0 }, cValue { x = 4.0; y = 5.0; z = 6.5 }).useContents { "$x $y $z" })
    println(tiny(cValue { v = 5 }).useContents { v })
    println(item(7, "named").useContents { "$id ${name?.toKString()} ${at.x} ${at.y} ${data[0]} ${data[2]}" })
    println(itemSum(item(3, "four")))
    println(bits(cValue { f = 2.5f }).useContents { "$f $i ${bytes[3]}" })
}

fun enums() {
    println(next(class_like.SECOND) == class_like.THIRD)
    println(loose(LOOSE_A) == LOOSE_B)
    println(mode(0))
    println(mode(2))
    println(mode(1).value)
    println(modeValue(Mode.MODE_C))
    println(Mode.entries.map { it.value })
}

fun fields() = memScoped {
    val set = alloc<Flags>()
    set.a = 6u; set.b = -7; set.c = 1000u; set.k = class_like.FIRST; set.wide = -123456789012L
    flags(set.ptr)
    println("${set.a} ${set.b} ${set.c} ${set.k} ${set.wide}")
    val items = allocArray<Item>(3)
    for (index in 0..<3) {
        items[index].id = index
        items[index].data[2] = index * 10
        items[index].at.x = index + 0.5f
    }
    println(total(items, 3))
    println(items[2].at.x)
    val holder = alloc<Item>()
    holder.name = "in scope".cstr.ptr
    println(holder.name?.toKString())
    println("${sizeOf<Item>()} ${alignOf<Vec3>()} ${sizeOf<Mixed>()} ${sizeOf<Color>()}")
    val copy = items[1].readValue()
    items[1].id = 100
    println(copy.useContents { id })
}

fun globals() {
    println("$counter ${title?.toKString()} ${origin.x} ${table[3]}")
    counter += 5
    println(counter)
    origin.y = 9f
    println(origin.y)
    println("$LIMIT $LABEL $RATIO")
    println(constructed())
}

fun pointers() {
    val handle = openIt(12)
    println(readIt(handle))
    closeIt(handle)
    println(readIt(null))
    println(apply(staticCFunction { v: CValue<Vec2>, k: Double -> v.useContents { cValue { x = y + k.toFloat(); y = 1f } } }, cValue { x = 1f; y = 2f }, 0.5).useContents { "$x $y" })
    println(apply(doubler(), cValue { x = 1f; y = 2f }, 0.5).useContents { "$x $y" })
    println(doubler()!!(cValue { x = 3f; y = 4f }, 1.0).useContents { "$x $y" })
    val list = mutableListOf<String>()
    val reference = StableRef.create(list)
    println(visitAll(staticCFunction(::visit), reference.asCPointer()))
    reference.dispose()
    println(list)
}

fun variadics() {
    println(sumAll(4, 1, 2.toByte(), 3.toShort(), 4))
    println(mixAll("ildsp", 1, 1L shl 33, 0.5f, "text", null))
    memScoped { println(mixAll("pd", alloc<IntVar>().ptr, 2.25)) }
    println(sumAll(3, *arrayOf(5, 6, 7)))
}

fun primitives() {
    println(many(-1, -2, 3, 1L shl 32 or 9, 1.5f, 2.5, 200u, 60000u, true))
    println("${negate(true)} ${negate(false)} ${high()} ${low()} ${word()}")
    val call = ::negate
    println(call(true))
}

fun main() {
    values()
    enums()
    fields()
    globals()
    pointers()
    variadics()
    primitives()
    structures()
    functions()
}
