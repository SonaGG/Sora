package gg.sona.sora.programs

internal class Rectangle(private val width: Long, private val height: Long) : Shape {
    override fun area(): Long = width * height
}
