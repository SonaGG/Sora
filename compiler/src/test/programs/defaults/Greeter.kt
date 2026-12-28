package defaults

open class Greeter(val name: String = "nobody", val times: Int = name.length) {
    open fun greet(greeting: String = "hi $name", mark: Char = '.') = "$greeting$mark"
}
