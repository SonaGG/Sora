package locals

open class Hidden<T>(private val value: T) {
    fun open() = value
}
