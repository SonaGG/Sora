package gg.sona.sora.klib

import java.lang.invoke.MethodHandles
import java.nio.ByteOrder

class CityHash private constructor(private val bytes: ByteArray) {
    private fun compute(): Long = when {
        bytes.size <= 16 -> hashUpTo16()
        bytes.size <= 32 -> hashUpTo32()
        bytes.size <= 64 -> hashUpTo64()
        else -> hashLong()
    }

    private fun long(position: Int): Long = LONGS.get(bytes, position) as Long

    private fun int(position: Int): Long = (INTS.get(bytes, position) as Int).toLong() and 0xFFFFFFFFL

    private fun byte(position: Int): Int = bytes[position].toInt() and 0xFF

    private fun hashUpTo16(): Long {
        val size = bytes.size
        val multiplier = K2 + size * 2
        return when {
            size >= 8 -> {
                val a = long(0) + K2
                val b = long(size - 8)
                val c = b.rotateRight(37) * multiplier + a
                val d = (a.rotateRight(25) + b) * multiplier
                combine(c, d, multiplier)
            }
            size >= 4 -> combine((int(0) shl 3) + size, int(size - 4), multiplier)
            size > 0 -> {
                val y = byte(0) + (byte(size ushr 1) shl 8)
                val z = size + (byte(size - 1) shl 2)
                mix(y * K2 xor z * K0) * K2
            }
            else -> K2
        }
    }

    private fun hashUpTo32(): Long {
        val size = bytes.size
        val multiplier = K2 + size * 2
        val a = long(0) * K1
        val b = long(8)
        val c = long(size - 8) * multiplier
        val d = long(size - 16) * K2
        return combine((a + b).rotateRight(43) + c.rotateRight(30) + d, a + (b + K2).rotateRight(18) + c, multiplier)
    }

    private fun hashUpTo64(): Long {
        val size = bytes.size
        val multiplier = K2 + size * 2
        val a = long(0) * K2
        val b = long(8)
        val c = long(size - 24)
        val d = long(size - 32)
        val e = long(16) * K2
        val f = long(24) * 9
        val g = long(size - 8)
        val h = long(size - 16) * multiplier
        val u = (a + g).rotateRight(43) + (b.rotateRight(30) + c) * 9
        val v = (a + g xor d) + f + 1
        val w = java.lang.Long.reverseBytes((u + v) * multiplier) + h
        val x = (e + f).rotateRight(42) + c
        val y = (java.lang.Long.reverseBytes((v + w) * multiplier) + g) * multiplier
        val z = e + f + c
        val left = java.lang.Long.reverseBytes((x + z) * multiplier + y) + b
        return mix((z + left) * multiplier + d + h) * multiplier + x
    }

    private fun hashLong(): Long {
        val size = bytes.size
        var x = long(size - 40)
        var y = long(size - 16) + long(size - 56)
        var z = combine(long(size - 48) + size, long(size - 24), DEFAULT_MULTIPLIER)
        val v = LongArray(2)
        val w = LongArray(2)
        absorb(size - 64, size.toLong(), z, v)
        absorb(size - 32, y + K1, x, w)
        x = x * K1 + long(0)
        for (position in 0..<(size - 1 and 63.inv()) step 64) {
            x = (x + y + v[0] + long(position + 8)).rotateRight(37) * K1
            y = (y + v[1] + long(position + 48)).rotateRight(42) * K1
            x = x xor w[1]
            y += v[0] + long(position + 40)
            z = (z + w[0]).rotateRight(33) * K1
            absorb(position, v[1] * K1, x + w[0], v)
            absorb(position + 32, z + w[1], y + long(position + 16), w)
            val previous = z
            z = x
            x = previous
        }
        val left = combine(v[0], w[0], DEFAULT_MULTIPLIER) + mix(y) * K1 + z
        return combine(left, combine(v[1], w[1], DEFAULT_MULTIPLIER) + x, DEFAULT_MULTIPLIER)
    }

    private fun absorb(position: Int, first: Long, second: Long, state: LongArray) {
        val a = first + long(position)
        val b = (second + a + long(position + 24)).rotateRight(21)
        val sum = a + long(position + 8) + long(position + 16)
        state[0] = sum + long(position + 24)
        state[1] = b + sum.rotateRight(44) + a
    }

    companion object {
        private const val K0 = -0x3c5a37a36834ced9L
        private const val K1 = -0x4b6d499041670d8dL
        private const val K2 = -0x651e95c4d06fbfb1L
        private const val DEFAULT_MULTIPLIER = -0x622015f714c7d297L
        private val LONGS = MethodHandles.byteArrayViewVarHandle(LongArray::class.java, ByteOrder.LITTLE_ENDIAN)
        private val INTS = MethodHandles.byteArrayViewVarHandle(IntArray::class.java, ByteOrder.LITTLE_ENDIAN)

        fun of(text: String): Long = CityHash(text.toByteArray()).compute()

        private fun mix(value: Long): Long = value xor (value ushr 47)

        private fun combine(left: Long, right: Long, multiplier: Long): Long {
            val first = mix((left xor right) * multiplier)
            return mix((right xor first) * multiplier) * multiplier
        }
    }
}
