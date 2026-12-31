package listloops

internal class Countdown(private val start: Int) : Iterable<Int> {
    override fun iterator(): Iterator<Int> = object : Iterator<Int> {
        private var left = start
        override fun hasNext() = left > 0
        override fun next() = left--
    }
}
