package gg.sona.sora.mir

class IntBuffer(capacity: Int = 16) {
    private var words = IntArray(capacity)

    var size = 0
        private set

    fun add(value: Int): Int {
        if (size == words.size) words = words.copyOf(size * 2)
        words[size] = value
        return size++
    }

    operator fun get(index: Int): Int = words[index]

    operator fun set(index: Int, value: Int) {
        words[index] = value
    }

    fun array(): IntArray = words
}
