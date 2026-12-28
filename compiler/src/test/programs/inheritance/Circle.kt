package inheritance

class Circle(val radius: Int) : Base(1, 2) {
    override val name get() = "circle"
    override fun area() = 3 * radius * radius
    override fun describe() = "round " + super.describe()
}
