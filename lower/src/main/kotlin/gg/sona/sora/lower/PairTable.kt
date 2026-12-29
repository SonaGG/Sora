package gg.sona.sora.lower

internal class PairTable {
    private var keys = LongArray(INITIAL)
    private var values = IntArray(INITIAL) { NONE }
    private var count = 0

    operator fun get(first: Int, second: Int): Int = values[slot(pack(first, second))]

    operator fun set(first: Int, second: Int, value: Int) {
        val key = pack(first, second)
        val slot = slot(key)
        if (values[slot] == NONE) count++
        keys[slot] = key
        values[slot] = value
        if (count * 2 > keys.size) grow()
    }

    private fun slot(key: Long): Int {
        var slot = (key * SPREAD ushr Int.SIZE_BITS).toInt() and keys.size - 1
        while (values[slot] != NONE && keys[slot] != key) slot = slot + 1 and keys.size - 1
        return slot
    }

    private fun grow() {
        val oldKeys = keys
        val oldValues = values
        keys = LongArray(oldKeys.size * 2)
        values = IntArray(oldKeys.size * 2) { NONE }
        for (index in oldKeys.indices) {
            if (oldValues[index] == NONE) continue
            val slot = slot(oldKeys[index])
            keys[slot] = oldKeys[index]
            values[slot] = oldValues[index]
        }
    }

    private fun pack(first: Int, second: Int): Long = first.toLong() shl Int.SIZE_BITS or (second.toLong() and 0xFFFF_FFFFL)

    companion object {
        const val NONE = -1
        private const val INITIAL = 64
        private const val SPREAD = -7046029254386353131L
    }
}
