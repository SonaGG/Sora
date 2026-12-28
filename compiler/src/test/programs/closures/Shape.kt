package closures

class Shape(val name: String, private val sides: Int) {
    fun describer(): () -> String = { "$name has $sides sides" }

    fun scaled(factor: Int): Int = sides * factor
}
