package fields

object First {
    val seen: String = describe(Second.name)
    val name: String = Registry.toString().take(0) + "first"
}
