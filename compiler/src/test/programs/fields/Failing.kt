package fields

class Failing(val number: Int) {
    val before: String = "before$number"
    val after: String

    init {
        Registry.failed = this
        if (number == 3) throw IllegalStateException("failed")
        after = "after$number"
    }
}
