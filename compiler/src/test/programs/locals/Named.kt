package locals

abstract class Named {
    abstract val name: String

    fun greet() = "Hello, $name"
}
