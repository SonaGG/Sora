package suspensions

class Gated(private val gate: Gate, private val inner: Source) : Source {
    override suspend fun next(): Int = gate.pass(inner.next() * 2) + 1
}
