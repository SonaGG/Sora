package promotion

class Tag(val number: Int) {
    lateinit var label: String

    val isLabelled get() = ::label.isInitialized
}
