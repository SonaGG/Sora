package classes

class Counter(start: Int) {
    var count = start
        private set
    private val history: Counter? = if (start > 0) Counter(start - 1) else null

    init {
        count += 10
    }

    constructor(text: String) : this(text.length) {
        count *= 2
    }

    fun depth(): Int = if (history == null) 1 else 1 + history.depth()
}
