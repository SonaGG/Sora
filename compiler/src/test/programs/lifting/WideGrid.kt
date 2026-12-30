package lifting

class WideGrid(values: IntArray, gap: Int, var extra: Long) : Grid(values, gap) {
    override fun touch(index: Int) {
        if (index % 3 == 0) gap -= 2
    }
}
