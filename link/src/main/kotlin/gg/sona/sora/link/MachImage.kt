package gg.sona.sora.link

import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class MachImage(contents: ByteArray) {
    private val bytes = ByteBuffer.wrap(contents).order(ByteOrder.LITTLE_ENDIAN)
    private val commands = generateSequence(HEADER_SIZE) { it + bytes.getInt(it + 4) }.take(bytes.getInt(COMMAND_COUNT)).toList()
    private val segments = commandsOf(SEGMENT)

    val isProgram: Boolean get() = bytes.getInt(FILE_KIND) == PROGRAM

    val isSigned: Boolean get() = commandsOf(SIGNATURE).isNotEmpty()

    fun move(distance: Long) {
        movePointers(distance)
        moveSymbols(distance)
        segments.forEach { moveSegment(it, distance) }
    }

    private fun commandsOf(kind: Int): List<Int> = commands.filter { bytes.getInt(it) == kind }

    private fun movePointers(distance: Long) {
        for (command in commandsOf(FIXUPS)) {
            val start = bytes.getInt(command + 8)
            val positions = bytes.duplicate().position(start).limit(start + bytes.getInt(command + 12))
            PointerPositions(positions) { bytes.getLong(segments[it] + SEGMENT_FILE_OFFSET) }.forEach { moveAddress(it.toInt(), distance) }
        }
    }

    private fun moveSymbols(distance: Long) {
        for (command in commandsOf(SYMBOLS)) {
            val start = bytes.getInt(command + 8)
            repeat(bytes.getInt(command + 12)) { moveAddress(start + it * SYMBOL_SIZE + SYMBOL_VALUE, distance) }
        }
    }

    private fun moveSegment(segment: Int, distance: Long) {
        moveAddress(segment + SEGMENT_ADDRESS, distance)
        repeat(bytes.getInt(segment + SECTION_COUNT)) { moveAddress(segment + SEGMENT_SIZE + it * SECTION_SIZE + SECTION_ADDRESS, distance) }
    }

    private fun moveAddress(position: Int, distance: Long) {
        val address = bytes.getLong(position)
        if (address >= PROGRAM_START) bytes.putLong(position, address + distance)
    }

    companion object {
        const val PROGRAM_START = 1L shl 32

        private const val PROGRAM = 0x2
        private const val SEGMENT = 0x19
        private const val SYMBOLS = 0x2
        private const val SIGNATURE = 0x1D
        private const val FIXUPS = 0x80000022.toInt()
        private const val HEADER_SIZE = 32
        private const val FILE_KIND = 12
        private const val COMMAND_COUNT = 16
        private const val SEGMENT_SIZE = 72
        private const val SEGMENT_ADDRESS = 24
        private const val SEGMENT_FILE_OFFSET = 40
        private const val SECTION_COUNT = 64
        private const val SECTION_SIZE = 80
        private const val SECTION_ADDRESS = 32
        private const val SYMBOL_SIZE = 16
        private const val SYMBOL_VALUE = 8
    }
}
