package delegates

open class Base(val offset: Int) {
    open fun shift(name: String, value: Int): Int = name.length + value + offset
}
