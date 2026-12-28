package operands

interface Sink<T> {
    fun accept(value: T): String
}
