package gg.sona.sora.link

import java.nio.ByteBuffer

internal class PointerPositions(private val codes: ByteBuffer, private val segmentStart: (Int) -> Long) {
    private var position = 0L

    fun forEach(visit: (Long) -> Unit) {
        while (codes.hasRemaining()) {
            val code = codes.get().toInt()
            val immediate = code and 0xF
            when (code and 0xF0) {
                DONE -> return
                SET_SEGMENT -> position = segmentStart(immediate) + next()
                ADD -> position += next()
                ADD_WORDS -> position += immediate * WORD
                REPEAT_IMMEDIATE -> visitAll(immediate.toLong(), 0, visit)
                REPEAT -> visitAll(next(), 0, visit)
                VISIT_AND_ADD -> visitAll(1, next(), visit)
                REPEAT_SKIPPING -> visitAll(next(), next(), visit)
            }
        }
    }

    private fun visitAll(count: Long, skipped: Long, visit: (Long) -> Unit) {
        for (index in 0 until count) {
            visit(position)
            position += WORD + skipped
        }
    }

    private fun next(): Long {
        var value = 0L
        var shift = 0
        do {
            val byte = codes.get().toLong()
            value = value or (byte and 0x7F shl shift)
            shift += 7
        } while (byte < 0)
        return value
    }

    private companion object {
        const val WORD = 8L
        const val DONE = 0x00
        const val SET_SEGMENT = 0x20
        const val ADD = 0x30
        const val ADD_WORDS = 0x40
        const val REPEAT_IMMEDIATE = 0x50
        const val REPEAT = 0x60
        const val VISIT_AND_ADD = 0x70
        const val REPEAT_SKIPPING = 0x80
    }
}
