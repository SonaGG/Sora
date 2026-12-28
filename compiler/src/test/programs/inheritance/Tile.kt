package inheritance

class Tile(side: Int, val color: String) : Square(side) {
    override val name = "tile $color"
    override val scale = 3
    override fun next() = super.next() + 1
}
