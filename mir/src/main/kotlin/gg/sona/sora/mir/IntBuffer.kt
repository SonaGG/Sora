package gg.sona.sora.mir

class IntBuffer(capacity: Int = 16) {
    private var words = IntArray(capacity)

    var size = 0
        private set

    fun add(value: Int): Int {
        if (size == words.size) words = words.copyOf(maxOf(size * 2, 16))
        words[size] = value
        return size++
    }

    operator fun get(index: Int): Int = words[index]

    operator fun set(index: Int, value: Int) {
        words[index] = value
    }

    fun clear() {
        size = 0
    }

    fun trim() {
        if (size < words.size) words = words.copyOf(size)
    }

    fun copy(): IntBuffer = IntBuffer(size).also { copy -> repeat(size) { copy.add(words[it]) } }

    fun array(): IntArray = words
}
