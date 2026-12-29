package fields

class Counter {
    var steps = 0
        private set

    fun step() {
        steps++
    }
}
