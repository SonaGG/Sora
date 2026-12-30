package allocationfree

internal class Circle(var radius: Int) : Shape {
    override fun area(): Int = radius * radius * 3
}
