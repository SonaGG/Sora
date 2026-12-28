package inheritance

interface Shape {
    val name: String
    fun area(): Int
    fun describe() = "$name: ${area()}"
}
