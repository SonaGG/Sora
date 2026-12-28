@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package interop

import kotlinx.cinterop.*
import shapes.*

fun mixed(first: Long, second: Double) = cValue<Mixed> { a = first; b = second }

fun vector(first: Double, second: Double, third: Double) = cValue<Vec3> { x = first; y = second; z = third }

fun three(first: Float) = cValue<Three> { x = first; y = first + 1; z = first + 2 }

fun structures() {
    val wide = cValue<Wide> { a = 30; b = 40 }
    println(swapped(mixed(10, 20.5), wide).useContents { "$a $b" })
    println(reverse(cValue { a = 7.5; b = 3; c = 1.25f }).useContents { "$a $b $c" })
    memScoped { println(slice("slice".cstr.ptr, 5).useContents { "${text?.toKString()} $length" }) }
    println(lift(three(1f), 0.5f).useContents { "$x $y $z" })
    println(shifted(cValue { a = 300; for (index in 0..<9) b[index] = index.toByte() }).useContents { "$a ${b[0]} ${b[8]}" })
    println(packed(cValue { a = 9; b = 2.25 }).useContents { "$a $b" })
    println(any(2.0).useContents { "$d $l ${v.x} ${v.y}" })
    println(crowded(1, 2, 3, 4, 5, wide, 6, mixed(7, 8.5)))
    println(floats(three(1f), three(2f), three(3f), cValue { x = 4f; y = 5f }, three(6f), 9.0))
    println(sumMixed(2, mixed(1, 2.0), vector(3.0, 4.0, 5.0), mixed(6, 7.0), vector(8.0, 9.0, 10.0)))
}

fun turn(vector: CValue<Vec3>, scale: Short, packed: CValue<Packed>): CValue<Vec3> {
    val (offset, factor) = packed.useContents { a to b }
    return vector.useContents { vector(x * scale, y + offset, z * factor) }
}

fun functions() {
    println(combined(staticCFunction { m, w, v, s, t ->
        val total = w.useContents { a * b } + v.useContents { x + y + z }.toLong()
        mixed(m.useContents { a } + total + s, t.useContents { x + y + z } + m.useContents { b })
    }))
    println(turned(staticCFunction(::turn), vector(1.0, 2.0, 3.0)))
    println(narrowed(staticCFunction { a, b, c, d -> if (d) (a + (b.toInt() - 249) + (c + 299)).toByte() else 0 }))
    memScoped { println(cut(staticCFunction { s, by -> s.useContents { cValue { text = this@useContents.text + by; length = this@useContents.length - by } } }, "sliced".cstr.ptr)) }
    println(lifted(staticCFunction { r, any, bytes ->
        val last = bytes.useContents { a + b[8] }
        any.useContents { v.x + v.y }.let { sum -> r.useContents { cValue { x = a.toFloat() + c; y = b + sum; z = last.toFloat() } } }
    }))
    println(combined(combiner()!!))
    println(combiner()!!(mixed(1, 2.5), cValue { a = 3; b = 4 }, vector(5.0, 6.0, 7.0), -8, three(9f)).useContents { "$a $b" })
    println(turner()!!(vector(1.0, 2.0, 3.0), -3, cValue { a = 4; b = 0.5 }).useContents { "$x $y $z" })
    println(narrower()!!(-5, 250u, -300, true))
}
