package allocationfree

internal class Square(var side: Int) : Shape {
    override fun area(): Int = side * side
}
