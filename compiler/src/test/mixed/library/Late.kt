package mixed.library

open class Late {
    lateinit var name: String

    val isNamed: Boolean get() = ::name.isInitialized

    inline fun named(create: () -> String): String {
        lateinit var created: String
        val assign = { value: String -> created = value }
        assign(create())
        name = created
        return name
    }
}
