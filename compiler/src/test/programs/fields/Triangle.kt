package fields

class Triangle(private val base: Int) : Shape {
    override fun area() = base * base / 2
}
