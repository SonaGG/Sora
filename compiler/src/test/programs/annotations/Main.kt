package annotations

fun sheet(weight: Double, vararg numbers: Int) =
    Sheet(Mark(weight = weight), Level.HIGH, numbers, arrayOf("a", "b"), arrayOf(Mark("c")), ubyteArrayOf(200u), 4_000_000_000u, String::class)

fun main() {
    println(Mark())
    println(Empty())
    println(Empty() == Empty())
    println(Mark("x") == Mark("y"))
    println(Mark(weight = Double.NaN) == Mark(weight = Double.NaN))
    println(Mark(weight = 0.0) == Mark(weight = -0.0))
    println(Mark().hashCode() == Mark("none").hashCode())
    println(Mark().hashCode())
    println(sheet(1.0, 1, 2) == sheet(1.0, 1, 2))
    println(sheet(1.0, 1, 2) == sheet(1.0, 1, 3))
    println(sheet(1.0, 1, 2).hashCode() == sheet(1.0, 1, 2).hashCode())
    println(sheet(1.0, 1, 2))
    println(setOf<Any>(Mark(), Mark(), Empty(), "Mark").size)
}
