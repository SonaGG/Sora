package fields

abstract class Base {
    private val seen = describe()

    abstract fun describe(): String

    fun seen() = seen
}
