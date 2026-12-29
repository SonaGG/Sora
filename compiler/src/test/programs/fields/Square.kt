package fields

class Square(private val side: Int) : Shape {
    override fun area() = side * side
}
