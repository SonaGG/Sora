package fields

class Circle(private val radius: Int) : Shape {
    override fun area() = radius * radius * 3
}
