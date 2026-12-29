package fields

object Registry {
    var seen = ""
    var last: Leaking? = null
    var failed: Failing? = null

    fun accept(value: Leaking) {
        last = value
        seen += value.describe() + ";"
    }
}
