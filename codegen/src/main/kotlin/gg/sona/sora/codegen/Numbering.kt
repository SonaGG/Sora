package gg.sona.sora.codegen

import gg.sona.sora.mir.IntBuffer

internal class Numbering(capacity: Int) {
    private val numbers = IntArray(capacity)
    val members = IntBuffer(64)

    fun of(member: Int): Int {
        val number = numbers[member]
        if (number != 0) return number - 1
        numbers[member] = members.size + 1
        return members.add(member)
    }

    fun clear() {
        for (index in 0..<members.size) numbers[members[index]] = 0
        members.clear()
    }
}
