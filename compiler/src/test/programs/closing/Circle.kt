package closing

class Circle(private val radius: Int) : Shape {
    override fun close() = println("close circle $radius")
}
