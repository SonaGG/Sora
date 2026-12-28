package locals

open class Reader<T> {
    open fun read(prefix: String, value: T) = "$prefix$value"

    open fun pick(value: T) = "generic $value"

    open fun pick(value: Int, times: Int = 2) = "number ${value * times}"
}
