package lifting

open class Grid(var values: IntArray, var gap: Int) {
    var visits = 0

    open fun touch(index: Int) {
        if (index % 5 == 0) gap++
    }

    fun shift(limit: Int): Int {
        var changes = gap - gap
        for (index in values.indices) {
            val old = values[index]
            val new = if (old < limit) old else old - gap
            if (new != old) {
                values[index] = new
                changes++
            }
        }
        return changes
    }

    fun shiftChanging(limit: Int): Int {
        var sum = gap
        for (index in values.indices) {
            if (values[index] < limit) sum += gap else gap = values[index]
        }
        return sum
    }

    fun shiftCalling(limit: Int): Int {
        var sum = gap
        for (index in values.indices) {
            if (values[index] < limit) sum = sum * 3 + gap
            touch(index)
        }
        return sum
    }

    fun shiftBoth(other: Grid, limit: Int): Int {
        var sum = gap + other.gap
        for (index in values.indices) {
            if (values[index] < limit) sum = sum * 3 + gap
            other.gap = index
        }
        return sum
    }

    fun visit(rows: Int, limit: Int): Int {
        var sum = gap
        for (row in 0..<rows) {
            for (index in values.indices) {
                if (values[index] < limit) sum += gap * row else visits++
            }
        }
        return sum
    }
}
