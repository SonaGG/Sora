package older

class Late {
    lateinit var name: String

    fun describe(): String = if (::name.isInitialized) name else "missing"
}
