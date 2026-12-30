package probing

class Links(size: Int, private var gap: Int) {
    val fields = IntArray(size * 5) { if (it % 5 == 2) it / 5 * 7 % 90 - 30 else it }

    fun move(start: Int, end: Int, place: Int): Int {
        var index = start
        while (index < end) {
            val old = fields[index * 5 + 2]
            val target = if (old > -2) old else fields.size - gap + old
            val new = if (target < place) target else target - fields.size + gap
            if (new != old) fields[index * 5 + 2] = new
            index++
        }
        return fields.contentHashCode()
    }

    fun jump(place: Int, limit: Int): Int {
        var index = 0
        while (index < fields.size / 5) {
            val old = fields[index * 5 + 2]
            val new = if (old < limit) old else limit
            if (new != old) fields[index * 5 + 2] = new
            index++
            if (index == place) index += gap
        }
        return fields.contentHashCode()
    }
}
