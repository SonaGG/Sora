package defaults

class Loud(name: String) : Greeter(name) {
    override fun greet(greeting: String, mark: Char) = greeting + mark + mark
}
