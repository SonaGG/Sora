package tuples

interface Described {
    fun describe(): String

    fun moved(by: Vector): Vector
}
