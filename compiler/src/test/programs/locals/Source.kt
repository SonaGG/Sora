package locals

interface Source<T> {
    val initial: T

    fun read(prefix: String = "<", value: T = initial): String

    fun identity(value: T): T = value
}
