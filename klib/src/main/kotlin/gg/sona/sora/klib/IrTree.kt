package gg.sona.sora.klib

class IrTree(capacity: Int = 1024) {
    var words = IntArray(maxOf(capacity, 16))
        private set

    var size = 0
        private set

    operator fun get(node: Int, slot: Int): Int = words[node + slot]

    fun kind(node: Int): NodeKind = KINDS[words[node]]

    fun long(node: Int, lowSlot: Int): Long =
        (words[node + lowSlot].toLong() and 0xFFFF_FFFFL) or (words[node + lowSlot + 1].toLong() shl Int.SIZE_BITS)

    fun next(node: Int): Int = words[node + Slot.NEXT]

    fun count(block: Int): Int = if (block == NONE) 0 else words[block]

    fun element(block: Int, index: Int): Int = words[block + 1 + index]

    inline fun forEachChild(node: Int, slot: Int, action: (Int) -> Unit) {
        var child = this[node, slot]
        while (child != NONE) {
            action(child)
            child = next(child)
        }
    }

    inline fun forEachElement(block: Int, action: (Int) -> Unit) {
        for (index in 0..<count(block)) action(element(block, index))
    }

    fun text(block: Int): String {
        val bytes = ByteArray(words[block])
        for (index in bytes.indices) bytes[index] = (words[block + 1 + index / 4] ushr (index % 4 * 8)).toByte()
        return StringDecoder.decode(bytes)
    }

    fun clear() {
        size = 0
    }

    internal fun truncate(size: Int) {
        this.size = size
    }

    internal fun set(node: Int, slot: Int, value: Int) {
        words[node + slot] = value
    }

    internal fun allocate(template: IntArray): Int {
        val node = reserve(template.size)
        template.copyInto(words, node)
        return node
    }

    internal fun append(node: Int, slot: Int, child: Int) {
        val last = words[node + slot + 1]
        if (last == NONE) words[node + slot] = child else words[last + Slot.NEXT] = child
        words[node + slot + 1] = child
    }

    internal fun openBlock(node: Int, slot: Int): Int {
        val existing = words[node + slot]
        if (existing != NONE && existing + 1 + words[existing] == size) return existing
        val count = count(existing)
        val block = reserve(count + 1)
        words[block] = count
        if (count > 0) words.copyInto(words, block + 1, existing + 1, existing + 1 + count)
        words[node + slot] = block
        return block
    }

    internal fun push(block: Int, value: Int) {
        val index = reserve(1)
        words[index] = value
        words[block]++
    }

    internal fun reserve(count: Int): Int {
        val start = size
        val end = start + count
        if (end < 0) throw MalformedKlibException("Decoded tree exceeds ${Int.MAX_VALUE} words")
        if (end > words.size) words = words.copyOf(grownCapacity(end))
        size = end
        return start
    }

    private fun grownCapacity(required: Int): Int =
        minOf(maxOf(words.size * 2L, required.toLong()), Int.MAX_VALUE - 8L).toInt()

    companion object {
        const val NONE = -1
        private val KINDS = NodeKind.entries.toTypedArray()
    }
}
