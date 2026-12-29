package contexts

open class Base(private val offset: Int) {
    open fun shift(name: String): Int = name.length + offset
}
