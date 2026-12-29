package contexts

class Context<T>(private val value: T) {
    fun measure(block: Context<T>.(T) -> Int): Int = block(value)
}
