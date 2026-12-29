package suspensions

class Counter : Source {
    private var last = 0

    override suspend fun next(): Int = ++last
}
