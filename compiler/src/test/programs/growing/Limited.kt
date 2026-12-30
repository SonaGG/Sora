package growing

class Limited(private val limit: Int) {
    private var items = LongArray(1)
    private var size = 0

    fun add(item: Long): Int {
        if (size == items.size) {
            check(size < limit) { "full at $size" }
            items = items.copyOf(minOf(limit, size * 2))
        }
        items[size++] = item
        return items.size
    }

    fun total(): Long = items.sum()
}
