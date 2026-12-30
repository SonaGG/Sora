package growing

class Steps {
    private var slots = IntArray(10)
    var size = 0
        private set
    val capacity: Int get() = slots.size

    fun push(value: Int) {
        var current = slots
        if (size >= current.size) current = resize()
        current[size++] = value
    }

    fun sum(): Int = slots.sum()

    private fun resize(): IntArray {
        val copy = slots.copyOf(slots.size * 2)
        slots = copy
        return copy
    }
}
