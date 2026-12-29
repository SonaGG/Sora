package vectors

class Merging(private val keys: FloatArray) {
    private val order = IntArray(keys.size) { it }

    fun sorted(): IntArray {
        sort(order, IntArray(keys.size), keys, 0, keys.size)
        return order
    }

    private fun sort(order: IntArray, scratch: IntArray, keys: FloatArray, from: Int, to: Int) {
        if (to - from < 2) return
        val middle = (from + to) ushr 1
        sort(order, scratch, keys, from, middle)
        sort(order, scratch, keys, middle, to)
        var left = from
        var right = middle
        var out = from
        while (left < middle && right < to) {
            if (keys[order[right]].compareTo(keys[order[left]]) > 0) scratch[out++] = order[right++] else scratch[out++] = order[left++]
        }
        while (left < middle) scratch[out++] = order[left++]
        while (right < to) scratch[out++] = order[right++]
        scratch.copyInto(order, from, from, to)
    }
}

fun merged(size: Int): Int {
    val keys = FloatArray(size) { ((it * 7919) % 4093).toFloat() }
    val ascending = FloatArray(size) { it.toFloat() }
    val descending = FloatArray(size) { -it.toFloat() }
    return listOf(keys, ascending, descending).fold(0) { hash, values -> hash * 31 + Merging(values).sorted().contentHashCode() }
}
