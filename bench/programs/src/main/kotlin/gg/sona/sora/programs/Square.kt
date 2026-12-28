package gg.sona.sora.programs

internal class Square(private val side: Long) : Shape {
    override fun area(): Long = side * side
}
