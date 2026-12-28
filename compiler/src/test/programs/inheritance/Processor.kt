package inheritance

abstract class Processor<T> {
    abstract fun process(value: T): T
    fun twice(value: T) = process(process(value))
}
