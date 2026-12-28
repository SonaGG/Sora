package traces

class Account(private val value: Int) {
    fun open(): Int {
        if (value > 2) throw IllegalStateException("too big: $value")
        return value
    }
}
