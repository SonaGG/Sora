package recursion

class Shelf(val label: String) {
    inner class Book(val title: String = "$label book ") {
        constructor(volume: Int, prefix: String = label + volume) : this(prefix)
    }
}
