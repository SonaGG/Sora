package inheritance

open class Square(val side: Int) : Base(side * 10, 1), Scaled {
    override val name: String get() = "square"
    override fun area() = side * side
    override fun next() = super.next() * 2
}
