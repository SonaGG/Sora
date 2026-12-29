@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package bitfields

import kotlinx.cinterop.*
fun main() = memScoped {
    val p = allocArray<LongVar>(4)
    val raw = p.rawValue
    p[0] = 0x0123456789abcdefL; p[1] = -81985529216486896L; p[2] = 0x5555555555555555L
    println(readBits(raw, 0, 1, false)); println(readBits(raw, 0, 1, true)); println(readBits(raw, 3, 5, true)); println(readBits(raw, 7, 18, false))
    println(readBits(raw, 5, 64, true)); println(readBits(raw, 64, 64, true)); println(readBits(raw, 60, 9, true)); println(readBits(raw, 33, 31, true))
    writeBits(raw, 3, 5, 21); println(p[0]); writeBits(raw, 7, 18, -1); println(p[0]); writeBits(raw, 5, 64, 0x7070707070707070L); println("${p[0]} ${p[1]}")
    writeBits(raw, 64, 64, 99); println(p[1]); writeBits(raw, 63, 2, 2); println("${p[0]} ${p[1]} ${p[2]}"); writeBits(raw, 128, 8, 255); println(p[2])
    val i = -5; val l = 0x1_ffff_fff0L
    println(i.signExtend<Long>()); println(l.narrow<Int>()); println(l.narrow<Short>()); println(i.toByte().signExtend<Int>())
}
