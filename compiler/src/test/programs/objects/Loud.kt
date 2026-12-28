package objects

object Loud : Greeter {
    val base: Greeter = English
    override fun greet() = base.greet() + "!"
}
