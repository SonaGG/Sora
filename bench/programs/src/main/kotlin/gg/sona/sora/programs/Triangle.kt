package gg.sona.sora.programs

internal class Triangle(private val base: Long, private val height: Long) : Shape {
    override fun area(): Long = base * height / 2
}
