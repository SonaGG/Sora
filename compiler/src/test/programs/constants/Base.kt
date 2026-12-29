package constants

abstract class Base(val limit: Int) {
    val seen = observe()

    abstract fun observe(): Int
}
