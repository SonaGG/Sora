package defaults

class Box(val side: Int) : Sized {
    override fun size(factor: Int) = side * factor
    fun grow(by: Int = side, again: Boolean = true): Box = if (again) Box(side + by).grow(again = false) else Box(side + by)
}
