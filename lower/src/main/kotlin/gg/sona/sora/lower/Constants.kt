package gg.sona.sora.lower

internal class Constants(size: Int) {
    private val states = ByteArray(size)
    private val values = LongArray(size)

    var isChanged = false

    operator fun get(index: Int): Long? = values[index].takeIf { states[index] == CONSTANT }

    fun isUnseen(index: Int): Boolean = states[index] == UNSEEN

    fun add(index: Int, value: Long) {
        if (states[index] == VARIES || states[index] == CONSTANT && values[index] == value) return
        states[index] = if (states[index] == UNSEEN) CONSTANT else VARIES
        values[index] = value
        isChanged = true
    }

    fun spoil(index: Int) {
        if (states[index] == VARIES) return
        states[index] = VARIES
        isChanged = true
    }

    private companion object {
        const val UNSEEN: Byte = 0
        const val CONSTANT: Byte = 1
        const val VARIES: Byte = 2
    }
}
