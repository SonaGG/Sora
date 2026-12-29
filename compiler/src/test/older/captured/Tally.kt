package captured

class Tally {
    lateinit var label: String

    val isLabelled: Boolean get() = ::label.isInitialized

    val add: (Int) -> Unit
    val total: () -> Int

    init {
        var sum = 0
        add = { sum += it }
        total = { sum }
    }
}
