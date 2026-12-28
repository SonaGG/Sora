package gg.sona.sora.codegen

import gg.sona.sora.mir.IntBuffer
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout

internal class PackedWriter {
    private var content = IntArray(INITIAL_CAPACITY)
    private var size = 0

    fun word(value: Int) {
        reserve(1)
        content[size++] = value
    }

    fun words(values: IntArray, count: Int = values.size) {
        reserve(count)
        System.arraycopy(values, 0, content, size, count)
        size += count
    }

    fun words(values: IntBuffer) = words(values.array(), values.size)

    fun bytes(value: ByteArray) {
        val count = (value.size + Int.SIZE_BYTES - 1) / Int.SIZE_BYTES
        reserve(count + 1)
        content[size++] = value.size
        if (count == 0) return
        content[size + count - 1] = 0
        MemorySegment.copy(value, 0, MemorySegment.ofArray(content), ValueLayout.JAVA_BYTE, size.toLong() * Int.SIZE_BYTES, value.size)
        size += count
    }

    fun finish(arena: Arena): MemorySegment {
        val result = arena.allocate(size.toLong() * Int.SIZE_BYTES, Int.SIZE_BYTES.toLong())
        MemorySegment.copy(content, 0, result, ValueLayout.JAVA_INT, 0, size)
        size = 0
        return result
    }

    private fun reserve(count: Int) {
        if (size + count > content.size) content = content.copyOf(maxOf(content.size * 2, size + count))
    }

    private companion object {
        const val INITIAL_CAPACITY = 1 shl 16
    }
}
