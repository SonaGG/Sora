package fields

object Second {
    val seen: String = describe(First.name)
    val name: String = Registry.toString().take(0) + "second"
}
