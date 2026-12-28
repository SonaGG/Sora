package gg.sona.sora.klib

import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout

internal class FingerprintState {
    var low = LOW_SEED
        private set

    var high = HIGH_SEED
        private set

    fun reset() {
        low = LOW_SEED
        high = HIGH_SEED
    }

    fun byte(value: Int) {
        val bits = (value and 0xFF).toLong()
        low = (low xor bits) * LOW_PRIME
        high = ((high xor bits) * HIGH_PRIME).rotateLeft(ROTATION)
    }

    fun long(value: Long) {
        for (shift in 0..<Long.SIZE_BITS step Byte.SIZE_BITS) byte((value ushr shift).toInt())
    }

    fun bytes(segment: MemorySegment, start: Int, end: Int) {
        for (offset in start..<end) byte(segment.get(ValueLayout.JAVA_BYTE, offset.toLong()).toInt())
    }

    fun finish() {
        val first = mix(low + high)
        high = mix(high xor first)
        low = first
    }

    private fun mix(value: Long): Long {
        var bits = value
        bits = (bits xor (bits ushr 33)) * MIX_FIRST
        bits = (bits xor (bits ushr 33)) * MIX_SECOND
        return bits xor (bits ushr 33)
    }

    private companion object {
        const val LOW_SEED = -0x340D631B7BDDDCDBL
        const val LOW_PRIME = 0x100000001B3L
        const val HIGH_SEED = 0x6A09E667F3BCC909L
        const val HIGH_PRIME = -0x61C8864680B583EBL
        const val MIX_FIRST = -0xAE502812AA7333L
        const val MIX_SECOND = -0x3B314601E57A13ADL
        const val ROTATION = 31
    }
}
