package closures

abstract class Greeter(protected val greeting: String) {
    open fun greet(): String = "from ${greeting.length}"
}
