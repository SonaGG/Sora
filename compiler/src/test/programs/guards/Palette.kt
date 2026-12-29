package guards

object Palette {
    private val colors: IntArray

    init {
        println("palette")
        colors = IntArray(16) { it * 3 }
    }

    fun at(index: Int) = colors[index and 15]
}
