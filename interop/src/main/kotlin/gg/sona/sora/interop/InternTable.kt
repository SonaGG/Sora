package gg.sona.sora.interop

internal class InternTable {
    val elements = ElementTable()
    private var hashes = IntArray(64)
    private var buckets = IntArray(128)

    val writer: MessageWriter get() = elements.writer

    fun commit(): Int {
        val hash = hash(writer.bytes, elements.start, writer.size)
        var bucket = hash and buckets.lastIndex
        while (buckets[bucket] != 0) {
            val index = buckets[bucket] - 1
            if (hashes[index] == hash && matches(index)) {
                elements.rollback()
                return index
            }
            bucket = bucket + 1 and buckets.lastIndex
        }
        val index = elements.commit()
        if (index == hashes.size) grow()
        hashes[index] = hash
        insert(index)
        return index
    }

    private fun matches(index: Int): Boolean {
        val bytes = writer.bytes
        return java.util.Arrays.equals(bytes, elements.start(index), elements.end(index), bytes, elements.start, writer.size)
    }

    private fun grow() {
        hashes = hashes.copyOf(hashes.size * 2)
        buckets = IntArray(buckets.size * 2)
        for (index in 0..<elements.count - 1) insert(index)
    }

    private fun insert(index: Int) {
        var bucket = hashes[index] and buckets.lastIndex
        while (buckets[bucket] != 0) bucket = bucket + 1 and buckets.lastIndex
        buckets[bucket] = index + 1
    }

    private fun hash(bytes: ByteArray, start: Int, end: Int): Int {
        var hash = 1
        for (index in start..<end) hash = hash * 31 + bytes[index]
        hash *= -0x61c88647
        return hash xor (hash ushr 15)
    }
}
