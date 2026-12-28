package inheritance

abstract class Base(protected val id: Int, tag: Byte) : Shape {
    val tag: Byte = tag
    var calls = 0

    open fun next(): Int {
        calls++
        return id + calls
    }

    override fun toString() = "Base$id"
}
